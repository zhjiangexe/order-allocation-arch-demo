package com.flowzati.archone.inbound;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.identity.application.store.UserStore;
import com.flowzati.archone.identity.domain.aggregate.User;
import com.flowzati.archone.identity.domain.enums.Role;
import com.flowzati.archone.inbound.application.invocation.MarkPutawayNeedsAttentionCommand;
import com.flowzati.archone.inbound.application.invocation.MarkPutawayStockedCommand;
import com.flowzati.archone.inbound.application.usecase.MarkPutawayNeedsAttentionUsecase;
import com.flowzati.archone.inbound.application.usecase.MarkPutawayStockedUsecase;
import com.flowzati.archone.testsupport.OrderFixtures;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import com.flowzati.archone.testsupport.SitDatabase;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 從 HTTP 登入開始，驗證 docs/architecture/inbound.md 的操作、權限與存檔。 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
@DisplayName("入庫單 API")
class InboundOrderApiIntegrationTest {

    private static final UUID OWNER_A = OrderFixtures.OWNER_ID;
    private static final UUID OWNER_B = OrderFixtures.OTHER_OWNER_ID;
    private static final String PASSWORD = "password";

    @LocalServerPort
    private int port;

    @Autowired
    private UserStore userStore;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MarkPutawayStockedUsecase markPutawayStockedUsecase;

    @Autowired
    private MarkPutawayNeedsAttentionUsecase markPutawayNeedsAttentionUsecase;

    private String warehouse;
    private String ownerStaffA;
    private String support;

    @BeforeEach
    void setUp() {
        OrderFixtures.seedCatalog(jdbcTemplate, OWNER_A, "SKU-1", "SKU-2");
        OrderFixtures.seedCatalog(jdbcTemplate, OWNER_B, "SKU-1");
        warehouse = logIn("warehouse", Role.WAREHOUSE_STAFF, Set.of());
        ownerStaffA = logIn("owner-a", Role.OWNER_STAFF, Set.of(OWNER_A));
        support = logIn("support", Role.SYSTEM_SUPPORT, Set.of());
    }

    @AfterEach
    void clearDatabase() {
        SitDatabase.clear(jdbcTemplate);
    }

    @Test
    @DisplayName("分兩車送達：到倉、驗收、超量確認與提前結束都存得回來，也記得是誰做的")
    void recordsTwoTrucks() {
        UUID order = create(ownerStaffA, OWNER_A, "PO-1");
        UUID truck1 = arrive(order);
        assertThat(field(inspect(order, truck1, 60, 5, "true"), "status")).isEqualTo("PARTIALLY_ARRIVED");
        assertThat(status(putAway(order, truck1, IdGenerator.nextId(), 40, null)))
                .isEqualTo(200);

        ResponseEntity<String> rejected = putAway(order, truck1, IdGenerator.nextId(), 25, null);
        assertThat(status(rejected)).isEqualTo(422);
        assertThat(field(rejected, "code")).isEqualTo("INBOUND_PUTAWAY_EXCEEDS_ACCEPTED");
        assertThat(status(putAway(order, truck1, IdGenerator.nextId(), 25, "重新點數為 65")))
                .isEqualTo(200);

        UUID truck2 = arrive(order);
        inspect(order, truck2, 35, 0, "null");
        assertThat(status(putAway(order, truck2, IdGenerator.nextId(), 30, null)))
                .isEqualTo(200);
        assertThat(status(post(warehouse, arrivals(order) + "/" + truck2 + "/putaway-closure", """
                {"reason": "搬運破損 5 箱"}
                """)))
                .isEqualTo(200);

        JsonNode saved = json(get(ownerStaffA, "/inbound-orders/" + order));
        assertThat(saved.get("status").asString()).isEqualTo("RECEIVING");
        assertThat(saved.get("receivingClosed").get("type").asString()).isEqualTo("ALL_RECEIVED");
        assertThat(saved.get("created").get("userId").asString()).isEqualTo(userId("owner-a"));
        JsonNode sku = saved.get("lines").get(0);
        assertThat(sku.get("acceptedQuantity").asInt()).isEqualTo(100);
        assertThat(sku.get("damagedQuantity").asInt()).isEqualTo(5);
        assertThat(sku.get("putawayQuantity").asInt()).isEqualTo(95);
        JsonNode first = saved.get("arrivals").get(0);
        assertThat(first.get("status").asString()).isEqualTo("STOCK_UPDATING");
        assertThat(first.get("putaways").size()).isEqualTo(2);
        JsonNode adjustment = first.get("quantityAdjustments").get(0);
        assertThat(adjustment.get("quantityBefore").asInt()).isEqualTo(60);
        assertThat(adjustment.get("quantityAfter").asInt()).isEqualTo(65);
        assertThat(adjustment.get("adjusted").get("reason").asString()).isEqualTo("重新點數為 65");
        assertThat(adjustment.get("adjusted").get("userId").asString()).isEqualTo(userId("warehouse"));
        JsonNode second = saved.get("arrivals").get(1);
        assertThat(second.get("sequence").asInt()).isEqualTo(2);
        assertThat(second.get("putawayClosed").get("reason").asString()).isEqualTo("搬運破損 5 箱");
        // 上架只記錄並發布；庫存由 inventory 收到後增加。
        assertThat(count("stock_quants")).isZero();
    }

    @Test
    @DisplayName("貨主單號重複時先擋下，確認後可以建立，兩張都查得到；相同編號重送不會多一張")
    void warnsAboutDuplicateOrderNumbers() {
        UUID first = create(ownerStaffA, OWNER_A, "PO-1");
        create(warehouse, OWNER_B, "PO-1");
        UUID second = IdGenerator.nextId();

        ResponseEntity<String> warned = post(ownerStaffA, "/inbound-orders", body(second, OWNER_A, "PO-1", false));
        assertThat(status(warned)).isEqualTo(409);
        assertThat(field(warned, "code")).isEqualTo("INBOUND_EXTERNAL_ORDER_NO_EXISTS");

        String confirmed = body(second, OWNER_A, "PO-1", true);
        assertThat(status(post(ownerStaffA, "/inbound-orders", confirmed))).isEqualTo(200);
        assertThat(status(post(ownerStaffA, "/inbound-orders", confirmed))).isEqualTo(200);
        assertThat(ids(get(ownerStaffA, "/inbound-orders?externalOrderNo=PO-1")))
                .containsExactly(second.toString(), first.toString());

        ResponseEntity<String> changed = post(ownerStaffA, "/inbound-orders", body(second, OWNER_A, "PO-2", true));
        assertThat(status(changed)).isEqualTo(409);
        assertThat(field(changed, "code")).isEqualTo("INBOUND_REQUEST_CONFLICT");
    }

    @Test
    @DisplayName("貨主人員只能建立、查看與取消自己貨主的入庫單，不能操作倉庫的步驟")
    void limitsOwnerStaff() {
        UUID own = create(ownerStaffA, OWNER_A, "PO-A");
        UUID foreign = create(warehouse, OWNER_B, "PO-B");
        UUID unknown = IdGenerator.nextId();

        assertThat(ids(get(ownerStaffA, "/inbound-orders"))).containsExactly(own.toString());
        assertThat(status(get(ownerStaffA, "/inbound-orders?ownerId=" + OWNER_B)))
                .isEqualTo(403);
        assertThat(status(post(ownerStaffA, "/inbound-orders", body(IdGenerator.nextId(), OWNER_B, "PO-C", false))))
                .isEqualTo(403);
        ResponseEntity<String> hidden = get(ownerStaffA, "/inbound-orders/" + foreign);
        assertThat(status(hidden)).isEqualTo(404);
        assertThat(hidden.getBody())
                .isEqualTo(get(ownerStaffA, "/inbound-orders/" + unknown)
                        .getBody()
                        .replace(unknown.toString(), foreign.toString()));
        assertThat(status(cancel(ownerStaffA, foreign))).isEqualTo(404);
        assertThat(warehouseSteps(ownerStaffA, own)).containsOnly(403);

        assertThat(field(cancel(ownerStaffA, own), "status")).isEqualTo("CANCELLED");
    }

    @Test
    @DisplayName("系統維運只能查看；沒有登入時一律拒絕")
    void limitsSupport() {
        UUID order = create(warehouse, OWNER_A, "PO-A");

        assertThat(status(get(support, "/inbound-orders/" + order))).isEqualTo(200);
        assertThat(ids(get(support, "/inbound-orders"))).containsExactly(order.toString());
        assertThat(status(post(support, "/inbound-orders", body(IdGenerator.nextId(), OWNER_A, "PO-C", false))))
                .isEqualTo(403);
        assertThat(status(cancel(support, order))).isEqualTo(403);
        assertThat(warehouseSteps(support, order)).containsOnly(403);
        assertThat(status(get(null, "/inbound-orders"))).isEqualTo(401);
    }

    @Test
    @DisplayName("撤回、結案與備註")
    void withdrawsClosesAndUpdatesNote() {
        UUID order = create(warehouse, OWNER_A, "PO-A");
        UUID wrongTruck = arrive(order);
        ResponseEntity<String> withdrawn = post(warehouse, arrivals(order) + "/" + wrongTruck + "/withdrawal", null);
        assertThat(field(withdrawn, "status")).isEqualTo("AWAITING_ARRIVAL");

        UUID truck = arrive(order);
        inspect(order, truck, 50, 0, "true");
        assertThat(status(exchange(HttpMethod.PUT, warehouse, "/inbound-orders/" + order + "/note", """
                {"note": "退回 3 箱預告外商品"}
                """)))
                .isEqualTo(200);
        JsonNode closed = json(post(warehouse, "/inbound-orders/" + order + "/receiving-closure", """
                {"reason": "貨主通知不送了"}
                """));
        assertThat(closed.get("note").asString()).isEqualTo("退回 3 箱預告外商品");
        assertThat(closed.get("receivingClosed").get("reason").asString()).isEqualTo("貨主通知不送了");

        ResponseEntity<String> late = arrive(order, IdGenerator.nextId());
        assertThat(status(late)).isEqualTo(409);
        assertThat(field(late, "code")).isEqualTo("INBOUND_RECEIVING_CLOSED");
    }

    @Test
    @DisplayName("清單依下一步篩選，數量與清單一致；推算的狀態隨每次操作更新")
    void filtersOrdersByNextStep() {
        UUID due = IdGenerator.nextId();
        post(warehouse, "/inbound-orders", body(due, OWNER_A, "PO-DUE", false).replace("2026-12-26", "2026-08-26"));
        UUID later = IdGenerator.nextId();
        post(
                warehouse,
                "/inbound-orders",
                body(later, OWNER_A, "PO-LATER", false).replace("2026-12-26", "2099-01-01"));
        UUID inspecting = create(warehouse, OWNER_A, "PO-INSPECT");
        arrive(inspecting);
        UUID puttingAway = create(warehouse, OWNER_A, "PO-PUT");
        UUID truck = arrive(puttingAway);
        inspect(puttingAway, truck, 100, 0, "null");
        putAway(puttingAway, truck, IdGenerator.nextId(), 40, null);
        UUID attention = create(warehouse, OWNER_A, "PO-ATTENTION");
        UUID stuckTruck = arrive(attention);
        inspect(attention, stuckTruck, 100, 0, "null");
        UUID stuck = IdGenerator.nextId();
        putAway(attention, stuckTruck, stuck, 100, null);
        markPutawayNeedsAttentionUsecase.mark(
                new MarkPutawayNeedsAttentionCommand(stuck, Instant.parse("2100-01-01T00:00:00Z")));
        UUID cancelled = create(warehouse, OWNER_A, "PO-CANCELLED");
        cancel(warehouse, cancelled);
        UUID done = create(warehouse, OWNER_B, "PO-DONE");
        UUID doneTruck = arrive(done);
        inspect(done, doneTruck, 100, 0, "null");
        UUID stocked = IdGenerator.nextId();
        putAway(done, doneTruck, stocked, 100, null);
        markPutawayStockedUsecase.mark(new MarkPutawayStockedCommand(stocked));

        assertFilter("UNFINISHED", "unfinished", due, inspecting, puttingAway, attention, later);
        assertFilter("DUE", "due", due);
        assertFilter("AWAITING_INSPECTION", "awaitingInspection", inspecting);
        assertFilter("AWAITING_PUTAWAY", "awaitingPutaway", puttingAway);
        assertFilter("NEEDS_ATTENTION", "needsAttention", attention);
        assertFilter("FINISHED", "finished", done, cancelled);
        assertThat(ids(get(warehouse, "/inbound-orders?externalOrderNo=po-c"))).containsExactly(cancelled.toString());
        assertThat(ids(get(warehouse, "/inbound-orders?externalOrderNo=%25"))).isEmpty();
        assertThat(json(get(ownerStaffA, "/inbound-orders/counts"))
                        .get("finished")
                        .asInt())
                .isEqualTo(1);
        assertThat(status(get(ownerStaffA, "/inbound-orders/counts?ownerId=" + OWNER_B)))
                .isEqualTo(403);
        assertThat(jdbcTemplate.queryForList("SELECT id, status FROM inbound_orders"))
                .hasSize(7)
                .allSatisfy(row -> assertThat(row.get("status"))
                        .isEqualTo(field(get(warehouse, "/inbound-orders/" + row.get("id")), "status")));
    }

    private void assertFilter(String filter, String count, UUID... expected) {
        assertThat(ids(get(warehouse, "/inbound-orders?filter=" + filter)))
                .containsExactly(Stream.of(expected).map(UUID::toString).toArray(String[]::new));
        assertThat(json(get(warehouse, "/inbound-orders/counts")).get(count).asInt())
                .isEqualTo(expected.length);
    }

    @Test
    @DisplayName("重新驗收會取代結果；備註、驗收與更正都查得到是誰、改前改後與原因")
    void keepsACompleteHistory() {
        UUID order = create(ownerStaffA, OWNER_A, "PO-1");
        exchange(HttpMethod.PUT, warehouse, "/inbound-orders/" + order + "/note", "{\"note\": \"易碎\"}");
        exchange(HttpMethod.PUT, warehouse, "/inbound-orders/" + order + "/note", "{\"note\": \"易碎，勿疊\"}");
        UUID truck = arrive(order);
        inspect(order, truck, 90, 10, "true");
        String reinspection = """
                {"lines": [{"skuCode": "SKU-1", "acceptedQuantity": 100, "damagedQuantity": 0}], "reason": "良品點錯"}
                """;
        ResponseEntity<String> corrected =
                post(warehouse, arrivals(order) + "/" + truck + "/reinspection", reinspection);
        assertThat(status(corrected)).isEqualTo(200);
        assertThat(json(corrected).get("lines").get(0).get("acceptedQuantity").asInt())
                .isEqualTo(100);
        assertThat(status(post(warehouse, arrivals(order) + "/" + truck + "/reinspection", reinspection)))
                .isEqualTo(200);

        JsonNode records = json(get(ownerStaffA, "/inbound-orders/" + order + "/records"));
        assertThat(records.valueStream().map(record -> record.get("type").asString()))
                .containsExactly(
                        "ORDER_CREATED",
                        "NOTE_CHANGED",
                        "NOTE_CHANGED",
                        "ARRIVAL_CONFIRMED",
                        "INSPECTED",
                        "REINSPECTED",
                        "RECEIVING_CLOSED");
        assertThat(records.get(0).get("userId").asString()).isEqualTo(userId("owner-a"));
        JsonNode note = records.get(2).get("changes").get(0);
        assertThat(note.get("before").asString()).isEqualTo("易碎");
        assertThat(note.get("after").asString()).isEqualTo("易碎，勿疊");
        JsonNode reinspected = records.get(5);
        assertThat(reinspected.get("userId").asString()).isEqualTo(userId("warehouse"));
        assertThat(reinspected.get("reason").asString()).isEqualTo("良品點錯");
        assertThat(reinspected.get("changes").size()).isEqualTo(2);
        assertThat(reinspected.get("changes").get(0).get("before").asString()).isEqualTo("90");
        assertThat(reinspected.get("changes").get(0).get("after").asString()).isEqualTo("100");

        UUID foreign = create(warehouse, OWNER_B, "PO-B");
        assertThat(status(get(ownerStaffA, "/inbound-orders/" + foreign + "/records")))
                .isEqualTo(404);
    }

    @Test
    @DisplayName("操作紀錄只能新增，資料庫擋下修改與刪除；操作被拒絕時不留紀錄")
    void neverChangesRecords() {
        UUID order = create(warehouse, OWNER_A, "PO-1");
        inspect(order, arrive(order), 90, 0, "true");
        int recorded = count("inbound_order_records");

        for (String change : List.of(
                "UPDATE inbound_order_records SET reason = 'x'",
                "DELETE FROM inbound_order_records",
                "UPDATE inbound_order_record_changes SET value_after = '1'",
                "DELETE FROM inbound_order_record_changes")) {
            assertThatThrownBy(() -> jdbcTemplate.update(change)).hasMessageContaining("only accepts new rows");
        }
        assertThat(status(cancel(warehouse, order))).isEqualTo(409);
        assertThat(count("inbound_order_records")).isEqualTo(recorded);
    }

    @Test
    @DisplayName("用到別張單的到倉或上架紀錄編號時拒絕，不會把那筆資料搬走")
    void neverTakesRecordsFromAnotherOrder() {
        UUID first = create(warehouse, OWNER_A, "PO-1");
        UUID truck = arrive(first);
        inspect(first, truck, 100, 0, "null");
        UUID putaway = IdGenerator.nextId();
        putAway(first, truck, putaway, 10, null);
        String before = get(warehouse, "/inbound-orders/" + first).getBody();

        UUID second = create(warehouse, OWNER_A, "PO-2");
        assertThat(field(arrive(second, truck), "code")).isEqualTo("INBOUND_REQUEST_CONFLICT");
        UUID otherTruck = arrive(second);
        inspect(second, otherTruck, 100, 0, "null");
        assertThat(field(putAway(second, otherTruck, putaway, 10, null), "code"))
                .isEqualTo("INBOUND_REQUEST_CONFLICT");

        assertThat(get(warehouse, "/inbound-orders/" + first).getBody()).isEqualTo(before);
    }

    @Test
    @DisplayName("商品或儲位不屬於這張單的貨主與倉庫時拒絕")
    void rejectsForeignMasterData() {
        UUID order = create(warehouse, OWNER_A, "PO-1");
        String unknownSku = body(IdGenerator.nextId(), OWNER_A, "PO-2", false).replace("SKU-1", "NO-SUCH-SKU");
        assertThat(status(post(warehouse, "/inbound-orders", unknownSku))).isEqualTo(400);

        UUID truck = arrive(order);
        inspect(order, truck, 100, 0, "null");
        String otherFacility = putawayBody(IdGenerator.nextId(), 10, null)
                .replace(OrderFixtures.LOCATION_ID.toString(), OrderFixtures.OTHER_LOCATION_ID.toString());
        assertThat(status(post(warehouse, arrivals(order) + "/" + truck + "/putaways", otherFacility)))
                .isEqualTo(400);
        assertThat(count("inbound_putaways")).isZero();
    }

    @Test
    @DisplayName("過了預定到倉日標示逾期，仍可到倉；重試不存在的上架紀錄時回報找不到")
    void reportsOverdueOrdersAndUnknownPutaways() {
        UUID order = IdGenerator.nextId();
        String overdue = body(order, OWNER_A, "PO-1", false).replace("2026-12-26", "2026-08-26");
        assertThat(field(post(warehouse, "/inbound-orders", overdue), "overdue"))
                .isEqualTo("true");

        UUID truck = IdGenerator.nextId();
        assertThat(field(arrive(order, truck), "overdue")).isEqualTo("false");

        ResponseEntity<String> unknown = post(
                warehouse,
                arrivals(order) + "/" + truck + "/putaways/" + IdGenerator.nextId() + "/stock-update-retry",
                null);
        assertThat(status(unknown)).isEqualTo(404);
        assertThat(field(unknown, "code")).isEqualTo("INBOUND_PUTAWAY_NOT_FOUND");
    }

    @Test
    @DisplayName("沒填必要欄位時指出是哪個欄位")
    void reportsInvalidFields() {
        UUID order = create(warehouse, OWNER_A, "PO-1");
        UUID truck = arrive(order);

        ResponseEntity<String> missing = post(warehouse, arrivals(order) + "/" + truck + "/inspection", """
                {"lines": [{"skuCode": "SKU-1", "acceptedQuantity": 1}]}
                """);

        assertThat(status(missing)).isEqualTo(400);
        assertThat(json(missing).get("errors").get(0).get("field").asString()).isEqualTo("lines[0].damagedQuantity");
        assertThat(status(cancel(warehouse, order, " "))).isEqualTo(400);
    }

    @Test
    @DisplayName("兩人同時上架時依序處理：合計不超過良品，剩餘 100 只有 10 次各 10 箱成功")
    void serializesConcurrentPutaways() throws Exception {
        UUID order = create(warehouse, OWNER_A, "PO-1");
        UUID truck = arrive(order);
        inspect(order, truck, 100, 0, "null");

        List<Integer> statuses = concurrently(16, () -> status(putAway(order, truck, IdGenerator.nextId(), 10, null)));

        assertThat(statuses).filteredOn(status -> status == 200).hasSize(10);
        assertThat(statuses).filteredOn(status -> status != 200).hasSize(6).containsOnly(409);
        assertThat(jdbcTemplate.queryForObject("SELECT SUM(quantity) FROM inbound_putaways", Integer.class))
                .isEqualTo(100);
    }

    @Test
    @DisplayName("兩台車同時確認到倉都會記下來，車次不重複")
    void recordsConcurrentArrivals() throws Exception {
        UUID order = create(warehouse, OWNER_A, "PO-1");

        assertThat(concurrently(6, () -> status(arrive(order, IdGenerator.nextId()))))
                .containsOnly(200);

        assertThat(jdbcTemplate.queryForList("SELECT sequence FROM inbound_arrivals ORDER BY sequence", Integer.class))
                .containsExactly(1, 2, 3, 4, 5, 6);
    }

    private List<Integer> concurrently(int times, Callable<Integer> request) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(times)) {
            List<Future<Integer>> responses = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                responses.add(executor.submit(() -> {
                    start.await();
                    return request.call();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> response : responses) {
                statuses.add(response.get());
            }
            return statuses;
        }
    }

    /** 只有倉庫人員能做的步驟。 */
    private List<Integer> warehouseSteps(String accessToken, UUID order) {
        String arrival = arrivals(order) + "/" + IdGenerator.nextId();
        List<Integer> statuses = new ArrayList<>();
        for (String path : List.of(
                "/inbound-orders/" + order + "/receiving-closure",
                arrivals(order),
                arrival + "/withdrawal",
                arrival + "/inspection",
                arrival + "/reinspection",
                arrival + "/quantity-adjustments",
                arrival + "/putaways",
                arrival + "/putaway-closure",
                arrival + "/putaways/" + IdGenerator.nextId() + "/stock-update-retry")) {
            statuses.add(status(post(accessToken, path, "{}")));
        }
        statuses.add(status(exchange(HttpMethod.PUT, accessToken, "/inbound-orders/" + order + "/note", "{}")));
        return statuses;
    }

    private UUID create(String accessToken, UUID ownerId, String externalOrderNo) {
        UUID order = IdGenerator.nextId();
        assertThat(status(post(accessToken, "/inbound-orders", body(order, ownerId, externalOrderNo, false))))
                .isEqualTo(200);
        return order;
    }

    private UUID arrive(UUID order) {
        UUID arrival = IdGenerator.nextId();
        assertThat(status(arrive(order, arrival))).isEqualTo(200);
        return arrival;
    }

    private ResponseEntity<String> arrive(UUID order, UUID arrival) {
        return post(warehouse, arrivals(order), "{\"arrivalId\": \"%s\"}".formatted(arrival));
    }

    private ResponseEntity<String> inspect(UUID order, UUID arrival, int accepted, int damaged, String moreExpected) {
        ResponseEntity<String> response =
                post(warehouse, arrivals(order) + "/" + arrival + "/inspection", """
                {"lines": [{"skuCode": "SKU-1", "acceptedQuantity": %d, "damagedQuantity": %d}], "moreExpected": %s}
                """.formatted(
                                accepted, damaged, moreExpected));
        assertThat(status(response)).isEqualTo(200);
        return response;
    }

    private ResponseEntity<String> putAway(UUID order, UUID arrival, UUID putaway, int quantity, String overageReason) {
        return post(
                warehouse,
                arrivals(order) + "/" + arrival + "/putaways",
                putawayBody(putaway, quantity, overageReason));
    }

    private static String putawayBody(UUID putaway, int quantity, String overageReason) {
        return """
                {"putawayId": "%s", "skuCode": "SKU-1", "locationId": "%s", "inDate": "2026-12-26",
                 "expiryDate": "2027-12-26", "quantity": %d, "overageReason": %s}
                """.formatted(
                        putaway,
                        OrderFixtures.LOCATION_ID,
                        quantity,
                        overageReason == null ? "null" : "\"" + overageReason + "\"");
    }

    private ResponseEntity<String> cancel(String accessToken, UUID order) {
        return cancel(accessToken, order, "貨主改期");
    }

    private ResponseEntity<String> cancel(String accessToken, UUID order, String reason) {
        return post(
                accessToken, "/inbound-orders/" + order + "/cancellation", "{\"reason\": \"%s\"}".formatted(reason));
    }

    private static String arrivals(UUID order) {
        return "/inbound-orders/" + order + "/arrivals";
    }

    private static String body(UUID order, UUID ownerId, String externalOrderNo, boolean duplicateConfirmed) {
        return """
                {"inboundOrderId": "%s", "ownerId": "%s", "facilityId": "%s", "externalOrderNo": "%s",
                 "expectedArrivalDate": "2026-12-26", "duplicateOrderNoConfirmed": %s,
                 "lines": [{"skuCode": "SKU-1", "expectedQuantity": 100}]}
                """.formatted(order, ownerId, OrderFixtures.FACILITY_ID, externalOrderNo, duplicateConfirmed);
    }

    private String logIn(String username, Role role, Set<UUID> ownerIds) {
        userStore.save(new User(
                IdGenerator.nextId(), username, username, passwordEncoder.encode(PASSWORD), role, true, ownerIds));
        return field(
                post(
                        null,
                        "/auth/login",
                        jsonMapper.writeValueAsString(Map.of("username", username, "password", PASSWORD))),
                "accessToken");
    }

    private String userId(String username) {
        return jdbcTemplate
                .queryForObject("SELECT id FROM users WHERE username = ?", UUID.class, username)
                .toString();
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    private ResponseEntity<String> get(String accessToken, String path) {
        return exchange(HttpMethod.GET, accessToken, path, null);
    }

    private ResponseEntity<String> post(String accessToken, String path, String body) {
        return exchange(HttpMethod.POST, accessToken, path, body);
    }

    private ResponseEntity<String> exchange(HttpMethod method, String accessToken, String path, String body) {
        RestClient.RequestBodySpec request = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(status -> true, (_, _) -> {})
                .build()
                .method(method)
                .uri(path);
        if (accessToken != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).body(body);
        }
        return request.retrieve().toEntity(String.class);
    }

    private static int status(ResponseEntity<String> response) {
        return response.getStatusCode().value();
    }

    private JsonNode json(ResponseEntity<String> response) {
        return jsonMapper.readTree(response.getBody());
    }

    private String field(ResponseEntity<String> response, String field) {
        return json(response).get(field).asString();
    }

    private List<String> ids(ResponseEntity<String> response) {
        assertThat(status(response)).isEqualTo(200);
        List<String> ids = new ArrayList<>();
        json(response).forEach(order -> ids.add(order.get("inboundOrderId").asString()));
        return ids;
    }
}

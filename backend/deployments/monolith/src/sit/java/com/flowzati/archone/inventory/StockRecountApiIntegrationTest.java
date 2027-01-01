package com.flowzati.archone.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.contracts.inventory.v1.StockAvailabilityIncreasedIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.identity.application.store.UserStore;
import com.flowzati.archone.identity.domain.aggregate.User;
import com.flowzati.archone.identity.domain.enums.Role;
import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.movement.infrastructure.observability.StockOperationHealthIndicator;
import com.flowzati.archone.testsupport.MovementFixtures;
import com.flowzati.archone.testsupport.OrderFixtures;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import com.flowzati.archone.testsupport.SitDatabase;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.contributor.Status;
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

/** 從 HTTP 登入開始，驗證複查：數的時候看不到帳、差多少要別人確認、確認後才更正並解開。 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
@DisplayName("複查 API")
class StockRecountApiIntegrationTest {

    private static final String PASSWORD = "password";
    private static final UUID SECOND_LOCATION_ID = UUID.fromString("00000000-0000-0000-0000-0000000000c7");
    private static final UUID ADJUSTMENT_LOCATION_ID = UUID.fromString("00000000-0000-0000-0000-0000000000d7");
    private static final LocalDate IN_DATE = LocalDate.of(2026, 8, 1);
    private static final LocalDate EXPIRY = LocalDate.of(2027, 8, 1);
    private static final LocalDate OTHER_EXPIRY = LocalDate.of(2027, 9, 1);

    @LocalServerPort
    private int port;

    @Autowired
    private UserStore userStore;

    @Autowired
    private StockQuantStore stockQuantStore;

    @Autowired
    private StockOperationHealthIndicator stockOperationHealthIndicator;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final UUID stock = IdGenerator.nextId();
    private String warehouse;
    private String ownerStaffA;
    private String support;
    private String anotherWarehouse;

    @BeforeEach
    void setUp() {
        OrderFixtures.seedCatalog(jdbcTemplate, OrderFixtures.OWNER_ID, "SKU-1");
        OrderFixtures.seedCatalog(jdbcTemplate, OrderFixtures.OTHER_OWNER_ID, "SKU-1");
        jdbcTemplate.update("""
                INSERT INTO stock_locations (id, facility_id, code, name, usage)
                VALUES (?, ?, 'WH-TEST/A-02', '測試倉／A-02', 'INTERNAL'),
                       (?, NULL, 'FIXTURE/Inventory', '盤點調整', 'INVENTORY')
                """, SECOND_LOCATION_ID, OrderFixtures.FACILITY_ID, ADJUSTMENT_LOCATION_ID);
        warehouse = logIn("warehouse", Role.WAREHOUSE_STAFF, Set.of());
        anotherWarehouse = logIn("warehouse-2", Role.WAREHOUSE_STAFF, Set.of());
        ownerStaffA = logIn("owner-a", Role.OWNER_STAFF, Set.of(OrderFixtures.OWNER_ID));
        support = logIn("support", Role.SYSTEM_SUPPORT, Set.of());
        save(stock, OrderFixtures.OWNER_ID, OrderFixtures.LOCATION_ID, EXPIRY, 100);
    }

    @AfterEach
    void clearDatabase() {
        SitDatabase.clear(jdbcTemplate);
    }

    @Test
    @DisplayName("差 5 件以內：數的人自己確認，庫存更正並解開；數之前看不到帳上數量，重送只算一次")
    void appliesASmallDifferenceImmediately() {
        UUID request = IdGenerator.nextId();
        assertThat(status(requestRecount(warehouse, request))).isEqualTo(200);
        assertThat(status(requestRecount(warehouse, request))).isEqualTo(200);

        ResponseEntity<String> listed = get(warehouse, recountsPath());
        assertThat(json(listed).size()).isOne();
        JsonNode recount = json(listed).get(0);
        assertThat(listed.getBody()).doesNotContain("100");
        assertThat(recount.get("expiryDates").get(0).asString()).isEqualTo(EXPIRY.toString());
        assertThat(recount.get("reports").size()).isOne();
        assertThat(recount.get("reports").get(0).get("cause").asString()).isEqualTo("REQUESTED");
        assertThat(recount.get("reports").get(0).get("reason").asString()).isEqualTo("數量不對");
        assertThat(recount.get("reports").get(0).get("reportedBy").asString()).isEqualTo(userId("warehouse"));
        assertThat(allocatable()).as("等複查時不能配給訂單").isZero();

        UUID countId = IdGenerator.nextId();
        ResponseEntity<String> counted = count(warehouse, recount, countId, line(EXPIRY, 96, 2));
        assertThat(field(counted, "status")).isEqualTo("APPLIED");
        assertThat(status(count(warehouse, recount, countId, line(EXPIRY, 96, 2))))
                .isEqualTo(200);
        ResponseEntity<String> different = count(warehouse, recount, countId, line(EXPIRY, 90, 2));
        assertThat(status(different)).isEqualTo(409);

        assertThat(onHand(stock)).as("壞的 2 件不算在庫存裡").isEqualTo(96);
        assertThat(allocatable()).isEqualTo(96);
        assertThat(availabilityEvents()).as("解開後通知等貨的訂單").isOne();
        JsonNode stockRecords = json(get(warehouse, "/stock-records?facilityId=" + OrderFixtures.FACILITY_ID));
        assertThat(stockRecords.size()).isOne();
        JsonNode stockRecord = stockRecords.get(0);
        assertThat(stockRecord.get("type").asString()).isEqualTo("RECOUNTED");
        assertThat(stockRecord.get("referenceId").asString()).isEqualTo(countId.toString());
        assertThat(stockRecord.get("reason").asString()).isEqualTo("外箱破了");
        assertThat(stockRecord.get("userId").asString()).isEqualTo(userId("warehouse"));
        assertThat(stockRecord.get("changes").get(0).get("onHandBefore").asInt())
                .isEqualTo(100);
        assertThat(stockRecord.get("changes").get(0).get("onHandAfter").asInt()).isEqualTo(96);
        JsonNode closed = onlyRecount(warehouse);
        assertThat(closed.get("closedAt").isNull()).isFalse();
        assertThat(closed.get("counts")
                        .get(0)
                        .get("lines")
                        .get(0)
                        .get("shelfQuantity")
                        .asInt())
                .isEqualTo(100);
        assertConsistent();
    }

    @Test
    @DisplayName("差超過 5 件：自己不能確認；貨主人員退回後重數，再由另一個人確認才更正")
    void waitsForAnotherPersonWhenTheDifferenceIsLarge() {
        requestRecount(warehouse, IdGenerator.nextId());
        JsonNode recount = onlyRecount(warehouse);
        UUID first = IdGenerator.nextId();
        assertThat(field(count(warehouse, recount, first, line(EXPIRY, 94, 0)), "status"))
                .isEqualTo("AWAITING_CONFIRMATION");
        assertThat(onHand(stock)).isEqualTo(100);

        ResponseEntity<String> self = confirm(warehouse, recount, first);
        assertThat(status(self)).isEqualTo(422);
        assertThat(field(self, "code")).isEqualTo("INVENTORY_STOCK_COUNT_NEEDS_ANOTHER_PERSON");
        for (ResponseEntity<String> blocked : List.of(
                count(warehouse, recount, IdGenerator.nextId(), line(EXPIRY, 100, 0)),
                post(warehouse, "/stock-quants/" + stock + "/location-correction", """
                        {"correctionId": "%s", "quantity": 1, "actualLocationId": "%s", "reason": "放錯儲位"}
                        """.formatted(
                                IdGenerator.nextId(), SECOND_LOCATION_ID)))) {
            assertThat(status(blocked)).isEqualTo(409);
            assertThat(field(blocked, "code")).isEqualTo("INVENTORY_STOCK_RECOUNT_AWAITING_CONFIRMATION");
        }

        assertThat(status(reject(ownerStaffA, recount, first, " "))).isEqualTo(400);
        assertThat(field(reject(ownerStaffA, recount, first, "差太多，再數一次"), "status"))
                .isEqualTo("REJECTED");
        assertThat(field(confirm(anotherWarehouse, recount, first), "code"))
                .isEqualTo("INVENTORY_STOCK_COUNT_NOT_AWAITING");
        UUID second = IdGenerator.nextId();
        count(warehouse, recount, second, line(EXPIRY, 93, 0));
        assertThat(field(confirm(anotherWarehouse, recount, second), "status")).isEqualTo("APPLIED");

        assertThat(onHand(stock)).isEqualTo(93);
        JsonNode counts = onlyRecount(warehouse).get("counts");
        assertThat(counts.size()).as("退回的那一次也留著").isEqualTo(2);
        assertThat(counts.get(0).get("decidedBy").asString()).isEqualTo(userId("warehouse-2"));
        assertThat(counts.get(1).get("decidedBy").asString()).isEqualTo(userId("owner-a"));
        assertThat(counts.get(1).get("rejectionReason").asString()).isEqualTo("差太多，再數一次");
        assertConsistent();
    }

    @Test
    @DisplayName("商品可以把門檻設成 0；同一個人 7 天內自己確認超過 20 件，也要由別人確認")
    void limitsWhatOnePersonConfirmsAlone() {
        for (int round = 1; round <= 4; round++) {
            requestRecount(warehouse, IdGenerator.nextId());
            assertThat(field(
                            count(warehouse, openRecount(), IdGenerator.nextId(), line(EXPIRY, 100 - 5 * round, 0)),
                            "status"))
                    .isEqualTo("APPLIED");
        }
        requestRecount(warehouse, IdGenerator.nextId());
        assertThat(field(count(warehouse, openRecount(), IdGenerator.nextId(), line(EXPIRY, 79, 0)), "status"))
                .as("前面合計 20 件，再多 1 件就要別人確認")
                .isEqualTo("AWAITING_CONFIRMATION");
        reject(anotherWarehouse, openRecount(), latestCount(), "重數");
        assertThat(field(count(anotherWarehouse, openRecount(), IdGenerator.nextId(), line(EXPIRY, 79, 0)), "status"))
                .as("別人自己的合計還沒超過")
                .isEqualTo("APPLIED");

        jdbcTemplate.update("UPDATE products SET recount_difference_limit = 0");
        requestRecount(anotherWarehouse, IdGenerator.nextId());
        assertThat(field(count(anotherWarehouse, openRecount(), IdGenerator.nextId(), line(EXPIRY, 80, 0)), "status"))
                .isEqualTo("AWAITING_CONFIRMATION");
        assertThat(onHand(stock)).isEqualTo(79);
    }

    @Test
    @DisplayName("已經揀走、還沒出貨的不算在架上；還要給訂單的數量不夠時先不能更正")
    void leavesPickedGoodsOutOfTheComparison() {
        Instant allocatedAt = PostgreSQLTestConfiguration.NOW.minusSeconds(1);
        UUID moveId = MovementFixtures.seedAssignedPicking(
                        jdbcTemplate,
                        OrderFixtures.allocatedOrder(
                                IdGenerator.nextId(), "SKU-1", 97, allocatedAt.minusSeconds(1), allocatedAt),
                        stock,
                        97)
                .movementId();
        requestRecount(warehouse, IdGenerator.nextId());
        JsonNode beforePicking = openRecount();
        seedPicked(moveId, 60);

        ResponseEntity<String> moved = count(warehouse, beforePicking, IdGenerator.nextId(), line(EXPIRY, 100, 0));
        assertThat(status(moved)).as("數的時候有人把貨拿走").isEqualTo(409);
        assertThat(field(moved, "code")).isEqualTo("INVENTORY_STOCK_CHANGED");
        ResponseEntity<String> stillAssigned =
                count(warehouse, openRecount(), IdGenerator.nextId(), line(EXPIRY, 36, 0));
        assertThat(status(stillAssigned)).as("少了 4 件，但只有 3 件沒有指定給訂單").isEqualTo(422);
        assertThat(field(stillAssigned, "code")).isEqualTo("INVENTORY_STOCK_RECOUNT_STILL_ASSIGNED");

        assertThat(field(count(warehouse, openRecount(), IdGenerator.nextId(), line(EXPIRY, 40, 0)), "status"))
                .isEqualTo("APPLIED");
        assertThat(onHand(stock)).as("架上 40 件加上揀走的 60 件，帳沒有錯").isEqualTo(100);
        assertThat(count("stock_records")).as("數量沒變就沒有異動").isZero();
        assertConsistent();
    }

    @Test
    @DisplayName("帳上的效期每一種都要填；架上多出別的效期時新增一批")
    void countsEachExpiryDate() {
        requestRecount(warehouse, IdGenerator.nextId());
        assertThat(status(count(warehouse, openRecount(), IdGenerator.nextId(), line(OTHER_EXPIRY, 2, 0))))
                .isEqualTo(400);
        assertThat(status(count(
                        warehouse,
                        openRecount(),
                        IdGenerator.nextId(),
                        line(EXPIRY, 98, 0) + ", {\"goodQuantity\": 2, \"damagedQuantity\": 0}")))
                .as("這個商品有效期，不能不填")
                .isEqualTo(400);
        assertThat(field(
                        count(
                                warehouse,
                                openRecount(),
                                IdGenerator.nextId(),
                                line(EXPIRY, 98, 0) + "," + line(OTHER_EXPIRY, 2, 0)),
                        "status"))
                .isEqualTo("APPLIED");

        assertThat(onHand(stock)).isEqualTo(98);
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT on_hand_quantity FROM stock_quants WHERE expiry_date = ?", Integer.class, OTHER_EXPIRY))
                .isEqualTo(2);
        assertConsistent();
    }

    @Test
    @DisplayName("只有倉庫人員能數；貨主人員只看得到、也只能確認自己貨主的")
    void limitsAccess() {
        UUID foreign = IdGenerator.nextId();
        save(foreign, OrderFixtures.OTHER_OWNER_ID, OrderFixtures.LOCATION_ID, EXPIRY, 10);
        String request = "/stock-quants/" + stock + "/recount-requests";
        assertThat(status(post(warehouse, "/stock-quants/" + foreign + "/recount-requests", requestBody())))
                .isEqualTo(200);
        JsonNode foreignRecount = onlyRecount(warehouse);
        UUID foreignCount = IdGenerator.nextId();
        count(warehouse, foreignRecount, foreignCount, line(EXPIRY, 0, 0));

        for (String token : List.of(ownerStaffA, support)) {
            assertThat(status(post(token, request, requestBody()))).isEqualTo(403);
            assertThat(status(count(token, foreignRecount, IdGenerator.nextId(), line(EXPIRY, 1, 0))))
                    .isEqualTo(403);
        }
        assertThat(json(get(support, recountsPath())).size()).isOne();
        assertThat(status(confirm(support, foreignRecount, foreignCount))).isEqualTo(403);
        assertThat(json(get(ownerStaffA, recountsPath())).size()).isZero();
        assertThat(status(confirm(ownerStaffA, foreignRecount, foreignCount))).isEqualTo(404);
        assertThat(status(reject(ownerStaffA, foreignRecount, foreignCount, "重數")))
                .isEqualTo(404);
        assertThat(status(get(null, recountsPath()))).isEqualTo(401);
        assertThat(onHand(foreign)).isEqualTo(10);
    }

    @Test
    @DisplayName("兩個人同時確認同一筆：只更正一次")
    void appliesOnceWhenConfirmedConcurrently() throws Exception {
        requestRecount(warehouse, IdGenerator.nextId());
        JsonNode recount = openRecount();
        UUID countId = IdGenerator.nextId();
        count(warehouse, recount, countId, line(EXPIRY, 90, 0));
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            List<Future<Integer>> results = List.of(anotherWarehouse, ownerStaffA).stream()
                    .map(token -> executor.submit(() -> {
                        start.await();
                        return status(confirm(token, recount, countId));
                    }))
                    .toList();
            start.countDown();
            assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(200, 404);
        }

        assertThat(onHand(stock)).isEqualTo(90);
        assertThat(count("stock_records")).isOne();
        assertConsistent();
    }

    @Test
    @DisplayName("回報的原因與數到的內容不能修改或刪除")
    void keepsReportsAndCountsUnchanged() {
        requestRecount(warehouse, IdGenerator.nextId());
        count(warehouse, openRecount(), IdGenerator.nextId(), line(EXPIRY, 90, 0));

        for (String statement : List.of(
                "UPDATE stock_recount_reports SET reason = '別的原因'",
                "DELETE FROM stock_count_lines",
                "UPDATE stock_count_lines SET good_quantity = 1")) {
            assertThatThrownBy(() -> jdbcTemplate.update(statement)).hasMessageContaining("only accepts new rows");
        }
    }

    private static String requestBody() {
        return requestBody(IdGenerator.nextId());
    }

    private static String requestBody(UUID requestId) {
        return "{\"requestId\": \"%s\", \"reason\": \"數量不對\"}".formatted(requestId);
    }

    private ResponseEntity<String> requestRecount(String accessToken, UUID requestId) {
        return post(accessToken, "/stock-quants/" + stock + "/recount-requests", requestBody(requestId));
    }

    private static String recountsPath() {
        return "/recounts?facilityId=" + OrderFixtures.FACILITY_ID;
    }

    private JsonNode onlyRecount(String accessToken) {
        JsonNode recounts = json(get(accessToken, recountsPath()));
        assertThat(recounts.size()).isOne();
        return recounts.get(0);
    }

    /** 還沒複查完的排在最前面。 */
    private JsonNode openRecount() {
        JsonNode recount = json(get(warehouse, recountsPath())).get(0);
        assertThat(recount.get("closedAt").isNull()).isTrue();
        return recount;
    }

    private UUID latestCount() {
        return UUID.fromString(openRecount().get("counts").get(0).get("countId").asString());
    }

    private static String line(LocalDate expiryDate, int good, int damaged) {
        return "{\"expiryDate\": \"%s\", \"goodQuantity\": %d, \"damagedQuantity\": %d}"
                .formatted(expiryDate, good, damaged);
    }

    private ResponseEntity<String> count(String accessToken, JsonNode recount, UUID countId, String lines) {
        return post(accessToken, "/recounts/" + recount.get("recountId").asString() + "/counts", """
                {"countId": "%s", "shelfVersion": "%s", "lines": [%s], "note": "外箱破了"}
                """.formatted(
                        countId, recount.get("shelfVersion").asString(), lines));
    }

    private ResponseEntity<String> confirm(String accessToken, JsonNode recount, UUID countId) {
        return post(
                accessToken,
                "/recounts/" + recount.get("recountId").asString() + "/counts/" + countId + "/confirmation",
                "{}");
    }

    private ResponseEntity<String> reject(String accessToken, JsonNode recount, UUID countId, String reason) {
        return post(
                accessToken,
                "/recounts/" + recount.get("recountId").asString() + "/counts/" + countId + "/rejection",
                "{\"reason\": \"%s\"}".formatted(reason));
    }

    private void seedPicked(UUID moveId, int quantity) {
        UUID shipmentId = IdGenerator.nextId();
        UUID pickingWorkId = IdGenerator.nextId();
        Timestamp now = Timestamp.from(PostgreSQLTestConfiguration.NOW);
        jdbcTemplate.update(
                "INSERT INTO outbound_shipments (id, order_id, owner_id, facility_id, created_at, dispatch_by,"
                        + " release_priority, status, stock_operation_id, external_order_no, delivery_method,"
                        + " ship_to_zone, ship_to_address)"
                        + " VALUES (?, ?, ?, ?, ?, ?, 50, 'CREATED', ?, 'EXT-1', 'OWN_FLEET', '100', '測試路 1 號')",
                shipmentId,
                IdGenerator.nextId(),
                OrderFixtures.OWNER_ID,
                OrderFixtures.FACILITY_ID,
                now,
                now,
                IdGenerator.nextId());
        jdbcTemplate.update(
                "INSERT INTO outbound_picking_works (id, shipment_id, status, version) VALUES (?, ?, 'OPEN', 0)",
                pickingWorkId,
                shipmentId);
        jdbcTemplate.update(
                "INSERT INTO outbound_pick_tasks (id, work_id, order_line_id, move_id, sku_code, source_location_id,"
                        + " requested_quantity, picked_quantity, status, confirmed_at, expiry_date)"
                        + " VALUES (?, ?, ?, ?, 'SKU-1', ?, ?, ?, 'PICKED', ?, ?)",
                IdGenerator.nextId(),
                pickingWorkId,
                IdGenerator.nextId(),
                moveId,
                OrderFixtures.LOCATION_ID,
                quantity,
                quantity,
                now,
                EXPIRY);
    }

    private int allocatable() {
        return jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(on_hand_quantity - reserved_quantity), 0) FROM allocatable_stock_quants",
                Integer.class);
    }

    /** 搬運明細、保留數量與每一列最後一次紀錄都對得起來。 */
    private void assertConsistent() {
        assertThat(stockOperationHealthIndicator.health().getStatus()).isEqualTo(Status.UP);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM stock_quants quant
                 WHERE quant.on_hand_quantity <> (
                     SELECT change.on_hand_after FROM stock_record_changes change
                      WHERE change.stock_quant_id = quant.id ORDER BY change.id DESC LIMIT 1)
                """, Integer.class)).isZero();
    }

    private void save(UUID id, UUID ownerId, UUID locationId, LocalDate expiryDate, int onHand) {
        stockQuantStore.save(new StockQuant(id, ownerId, locationId, "SKU-1", IN_DATE, expiryDate, onHand, 0, null));
    }

    private int onHand(UUID stockQuantId) {
        return stockQuantStore.findById(stockQuantId).orElseThrow().getOnHandQuantity();
    }

    private int availabilityEvents() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM event_outbox WHERE type = ?",
                Integer.class,
                StockAvailabilityIncreasedIntegrationEvent.EVENT_TYPE);
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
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
}

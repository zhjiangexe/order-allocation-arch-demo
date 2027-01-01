package com.flowzati.archone.bootstrap.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.identity.application.store.UserStore;
import com.flowzati.archone.identity.domain.aggregate.User;
import com.flowzati.archone.identity.domain.enums.Role;
import com.flowzati.archone.ordering.application.store.OrderStore;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.MovementLine;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.testsupport.OrderFixtures;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import com.flowzati.archone.testsupport.SitDatabase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.StreamSupport;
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

/** 從 HTTP 登入開始，驗證 docs/architecture/authentication.md 的權限表。 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
@DisplayName("角色與貨主權限")
class OwnerAccessIntegrationTest {

    private static final UUID OWNER_A = OrderFixtures.OWNER_ID;
    private static final UUID OWNER_B = OrderFixtures.OTHER_OWNER_ID;
    private static final UUID FACILITY_ONLY_B = UUID.fromString("00000000-0000-0000-0000-0000000000b9");
    private static final UUID UNKNOWN_ID = UUID.fromString("00000000-0000-0000-0000-00000000ffff");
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
    private CreateShipmentUsecase createShipmentUsecase;

    @Autowired
    private OrderStore orderStore;

    private String warehouse;
    private String ownerStaffA;
    private String ownerStaffWithoutOwner;
    private String support;
    private String orderA;
    private String orderB;

    @BeforeEach
    void setUp() {
        OrderFixtures.seedCatalog(jdbcTemplate, OWNER_A, "SKU-1");
        OrderFixtures.seedCatalog(jdbcTemplate, OWNER_B, "SKU-1");
        jdbcTemplate.update("INSERT INTO facilities (id, code, name) VALUES (?, 'WH-B', '只有乙貨主使用')", FACILITY_ONLY_B);
        jdbcTemplate.update(
                "INSERT INTO stock_locations (id, facility_id, code, name, usage) VALUES (?, ?, 'WH-B/Stock', '庫存', 'INTERNAL')",
                IdGenerator.nextId(),
                FACILITY_ONLY_B);
        jdbcTemplate.update(
                "INSERT INTO owner_facilities (owner_id, facility_id) VALUES (?, ?)", OWNER_B, FACILITY_ONLY_B);
        warehouse = logIn("warehouse", Role.WAREHOUSE_STAFF, Set.of());
        ownerStaffA = logIn("owner-a", Role.OWNER_STAFF, Set.of(OWNER_A));
        ownerStaffWithoutOwner = logIn("owner-none", Role.OWNER_STAFF, Set.of());
        support = logIn("support", Role.SYSTEM_SUPPORT, Set.of());
        orderA = placeOrder(warehouse, OWNER_A, "ORDER-A");
        orderB = placeOrder(warehouse, OWNER_B, "ORDER-B");
    }

    @AfterEach
    void clearDatabase() {
        SitDatabase.clear(jdbcTemplate);
    }

    @Test
    @DisplayName("訂單清單：貨主人員只看到自己的貨主，沒有貨主時是空的，其他角色看到全部")
    void listsOnlyAccessibleOrders() {
        assertThat(values(get(ownerStaffA, "/orders"), "externalOrderNo")).containsExactly("ORDER-A");
        assertThat(values(get(ownerStaffWithoutOwner, "/orders"), "externalOrderNo"))
                .isEmpty();
        assertThat(values(get(warehouse, "/orders"), "externalOrderNo"))
                .containsExactlyInAnyOrder("ORDER-A", "ORDER-B");
        assertThat(values(get(support, "/orders"), "externalOrderNo")).containsExactlyInAnyOrder("ORDER-A", "ORDER-B");
        assertThat(values(get(ownerStaffWithoutOwner, "/stock-operations"), "operation"))
                .isEmpty();
    }

    @Test
    @DisplayName("貨主清單只列出可存取的貨主")
    void listsOnlyAccessibleOwners() {
        assertThat(values(get(ownerStaffA, "/owners"), "ownerId")).containsExactly(OWNER_A.toString());
        assertThat(values(get(ownerStaffWithoutOwner, "/owners"), "ownerId")).isEmpty();
        assertThat(values(get(support, "/owners"), "ownerId")).hasSize(2);
    }

    @Test
    @DisplayName("指定沒有權限的貨主一律回 403")
    void rejectsForeignOwner() {
        for (String path : List.of(
                "/orders?ownerId=%s",
                "/stock-operations?ownerId=%s",
                "/stock-quants?locationId=" + OrderFixtures.LOCATION_ID + "&ownerId=%s",
                "/committable-stock?facilityId=" + OrderFixtures.FACILITY_ID + "&ownerId=%s",
                "/owners/%s/products",
                "/owners/%s/facilities",
                "/owners/%s/products/P-TEST/skus")) {
            assertThat(status(get(ownerStaffA, path.formatted(OWNER_A))))
                    .as(path)
                    .isEqualTo(200);
            assertThat(status(get(ownerStaffA, path.formatted(OWNER_B))))
                    .as(path)
                    .isEqualTo(403);
            assertThat(status(get(support, path.formatted(OWNER_B)))).as(path).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("替沒有權限的貨主下單回 403，沒有建立訂單；替自己的貨主下單成功")
    void placesOrdersOnlyForAccessibleOwners() {
        assertThat(status(post(ownerStaffA, "/orders", orderBody(OWNER_B, "FOREIGN"))))
                .isEqualTo(403);
        assertThat(status(post(support, "/orders", orderBody(OWNER_A, "SUPPORT"))))
                .isEqualTo(403);
        assertThat(count("orders")).isEqualTo(2);

        assertThat(status(post(ownerStaffA, "/orders", orderBody(OWNER_A, "OWN"))))
                .isEqualTo(200);
        assertThat(count("orders")).isEqualTo(3);
    }

    @Test
    @DisplayName("用編號查沒有權限的訂單，回應與訂單不存在相同")
    void hidesForeignOrders() {
        for (String path : List.of(
                "/orders/%s",
                "/demo/orders/%s/fulfillment",
                "/orders/%s/records",
                "/orders/%s/cancellation-requests/00000000-0000-7000-8000-000000000002")) {
            ResponseEntity<String> foreign = get(ownerStaffA, path.formatted(orderB));
            ResponseEntity<String> unknown = get(ownerStaffA, path.formatted(UNKNOWN_ID));

            assertThat(status(foreign)).as(path).isEqualTo(404);
            assertThat(foreign.getBody()).as(path).isEqualTo(unknown.getBody().replace(UNKNOWN_ID.toString(), orderB));
        }
        assertThat(status(get(ownerStaffA, "/orders/" + orderA))).isEqualTo(200);
        assertThat(status(get(ownerStaffA, "/demo/orders/" + orderA + "/fulfillment")))
                .isEqualTo(200);
        assertThat(status(get(support, "/orders/" + orderB))).isEqualTo(200);
    }

    @Test
    @DisplayName("只能取消有權限的訂單；系統維運人員不能取消")
    void cancelsOnlyAccessibleOrders() {
        assertThat(status(cancel(ownerStaffA, orderB))).isEqualTo(404);
        assertThat(status(cancel(support, orderA))).isEqualTo(403);
        assertThat(count("cancellation_processes")).isZero();

        assertThat(status(cancel(ownerStaffA, orderA))).isEqualTo(202);
        assertThat(count("cancellation_processes")).isEqualTo(1);
    }

    @Test
    @DisplayName("操作紀錄列出誰建單、誰申請取消與原因，新的在前；操作的人來自登入身分")
    void recordsWhoPlacedAndWhoAskedToCancel() {
        assertThat(status(cancel(ownerStaffA, orderA))).isEqualTo(202);

        JsonNode records = json(get(ownerStaffA, "/orders/" + orderA + "/records"));

        assertThat(records).hasSize(2);
        JsonNode requested = records.get(0);
        assertThat(requested.get("source").asString()).isEqualTo("CANCELLATION");
        assertThat(requested.get("type").asString()).isEqualTo("REQUESTED");
        assertThat(requested.get("userId").asString()).isEqualTo(userId("owner-a"));
        assertThat(requested.get("reason").asString()).isEqualTo("測試取消");
        JsonNode placed = records.get(1);
        assertThat(placed.get("source").asString()).isEqualTo("ORDER");
        assertThat(placed.get("type").asString()).isEqualTo("PLACED");
        assertThat(placed.get("userId").asString()).isEqualTo(userId("warehouse"));
        assertThat(placed.get("at").asString())
                .as("時間由資料庫填入，不是請求帶來的時間")
                .isLessThan(requested.get("at").asString())
                .doesNotStartWith("2026-07-01");

        // 同一個申請重送，回覆「已經申請過」，不會多一筆。
        assertThat(status(cancel(ownerStaffA, orderA))).isEqualTo(200);
        assertThat(json(get(ownerStaffA, "/orders/" + orderA + "/records"))).hasSize(2);
        assertThat(json(get(support, "/orders/" + orderB + "/records"))).hasSize(1);
    }

    @Test
    @DisplayName("沒有權限的設施與不存在的設施一樣回空清單")
    void hidesForeignFacilities() {
        assertThat(values(get(ownerStaffA, "/facilities/" + OrderFixtures.FACILITY_ID + "/locations"), "locationId"))
                .hasSize(1);
        assertThat(values(get(ownerStaffA, "/facilities/" + FACILITY_ONLY_B + "/locations"), "locationId"))
                .isEmpty();
        assertThat(values(get(warehouse, "/facilities/" + FACILITY_ONLY_B + "/locations"), "locationId"))
                .hasSize(1);
    }

    @Test
    @DisplayName("只有倉庫人員能收貨")
    void onlyWarehouseStaffReceivesStock() {
        assertThat(status(post(ownerStaffA, "/stock-receipts", receiptBody()))).isEqualTo(403);
        assertThat(status(post(support, "/stock-receipts", receiptBody()))).isEqualTo(403);
        assertThat(count("stock_quants")).isZero();

        assertThat(status(post(warehouse, "/stock-receipts", receiptBody()))).isEqualTo(200);
        assertThat(count("stock_quants")).isEqualTo(1);
    }

    @Test
    @DisplayName("出貨清單：貨主人員只看到自己貨主的單；只有倉庫人員能放行、收回、調到最前面")
    void onlyWarehouseStaffReleasesShipments() {
        UUID shipmentA = createShipment(OWNER_A);
        UUID shipmentB = createShipment(OWNER_B);
        String queue = "/shipments?facilityId=" + OrderFixtures.FACILITY_ID;

        assertThat(values(get(warehouse, queue), "shipmentId"))
                .containsExactlyInAnyOrder(shipmentA.toString(), shipmentB.toString());
        assertThat(values(get(support, queue), "shipmentId")).hasSize(2);
        assertThat(values(get(ownerStaffA, queue), "shipmentId")).containsExactly(shipmentA.toString());
        assertThat(values(get(ownerStaffA, queue), "externalOrderNo"))
                .as("出貨單建立時記下貨主單號")
                .allMatch(orderNo -> orderNo.startsWith("EXT-"));
        assertThat(values(get(ownerStaffWithoutOwner, queue), "shipmentId")).isEmpty();
        assertThat(status(get(ownerStaffA, queue + "&ownerId=" + OWNER_B))).isEqualTo(403);
        assertThat(values(get(ownerStaffA, "/shipments?facilityId=" + FACILITY_ONLY_B), "shipmentId"))
                .isEmpty();
        assertThat(status(get(null, queue))).isEqualTo(401);

        String release = releaseBody(shipmentA, shipmentB);
        String reason = "{\"reason\": \"客戶要改地址\"}";
        for (String token : List.of(ownerStaffA, support)) {
            assertThat(status(post(token, "/waves", release))).isEqualTo(403);
            assertThat(status(post(token, "/shipments/" + shipmentA + "/unrelease", reason)))
                    .isEqualTo(403);
            assertThat(status(post(token, "/shipments/" + shipmentA + "/expedite", reason)))
                    .isEqualTo(403);
        }
        assertThat(count("outbound_waves")).isZero();

        JsonNode released = json(post(warehouse, "/waves", release));
        assertThat(released.get("releasedShipmentIds")).hasSize(2);
        assertThat(released.get("skippedShipmentIds")).isEmpty();
        assertThat(jdbcTemplate.queryForObject("SELECT released_by FROM outbound_waves", UUID.class))
                .hasToString(userId("warehouse"));
        // 同一個波次 ID 重送不會再放行一次。
        assertThat(status(post(warehouse, "/waves", release))).isEqualTo(200);
        assertThat(count("outbound_waves")).isOne();

        assertThat(status(post(warehouse, "/shipments/" + shipmentA + "/unrelease", "{\"reason\": \" \"}")))
                .as("收回一定要寫原因")
                .isEqualTo(400);
        JsonNode unreleased = json(post(warehouse, "/shipments/" + shipmentA + "/unrelease", reason));
        assertThat(unreleased.get("changed").asBoolean()).isTrue();
        assertThat(json(post(warehouse, "/shipments/" + shipmentA + "/unrelease", reason))
                        .get("changed")
                        .asBoolean())
                .isFalse();
        assertThat(json(post(warehouse, "/shipments/" + shipmentB + "/expedite", "{\"reason\": \"急件\"}"))
                        .get("changed")
                        .asBoolean())
                .isTrue();
        assertThat(status(post(warehouse, "/shipments/" + UNKNOWN_ID + "/unrelease", reason)))
                .isEqualTo(404);
        assertThat(status(post(warehouse, "/waves", releaseBody(shipmentB))))
                .as("選到的單都已經放行過")
                .isEqualTo(409);

        JsonNode afterwards = json(get(warehouse, queue));
        assertThat(afterwards.get(0).get("shipmentId").asString())
                .as("調到最前面的單排第一")
                .isEqualTo(shipmentB.toString());
        assertThat(afterwards.get(0).get("status").asString()).isEqualTo("RELEASED");
        assertThat(afterwards.get(1).get("status").asString()).isEqualTo("CREATED");
        assertThat(jdbcTemplate.queryForList(
                        "SELECT type || ':' || recorded_by FROM outbound_shipment_records"
                                + " WHERE shipment_id = ? AND recorded_by IS NOT NULL ORDER BY recorded_at, id",
                        String.class,
                        shipmentA))
                .containsExactly("RELEASED:" + userId("warehouse"), "UNRELEASED:" + userId("warehouse"));
    }

    @Test
    @DisplayName("快到期：貨主只看得到自己的；不夠新鮮的貨只有貨主人員能同意照出；沒低於設定、沒效期或賣完的不列出")
    void onlyOwnerStaffAcceptsShortDatedGoods() {
        UUID shipmentA = createShipment(OWNER_A);
        jdbcTemplate.update(
                "UPDATE products SET has_expiry_date = TRUE, min_remaining_days = 30 WHERE owner_id = ?", OWNER_A);
        insertStock(OWNER_A, "2026-08-26", 1);
        insertStock(OWNER_A, "2026-09-25", 2);
        insertStock(OWNER_A, "2026-10-02", 3);
        insertStock(OWNER_A, "2026-10-03", 4);
        insertStock(OWNER_A, "2026-08-28", 0);

        JsonNode stock = json(get(ownerStaffA, "/short-dated-stock?ownerId=" + OWNER_A));
        assertThat(StreamSupport.stream(stock.spliterator(), false)
                        .map(item -> item.get("onHandQuantity").asInt() + ":"
                                + item.get("remainingDays").asInt()))
                .containsExactly("1:-1", "2:29", "3:36");
        assertThat(stock.get(0).get("minRemainingDays").asInt()).isEqualTo(30);
        assertThat(status(get(ownerStaffA, "/short-dated-stock?ownerId=" + OWNER_B)))
                .isEqualTo(403);
        assertThat(status(get(warehouse, "/short-dated-stock?ownerId=" + OWNER_A)))
                .isEqualTo(200);

        assertThat(values(get(ownerStaffA, "/short-dated-shipments?ownerId=" + OWNER_A), "shipmentId"))
                .isEmpty();
        assertThat(status(get(ownerStaffA, "/short-dated-shipments?ownerId=" + OWNER_B)))
                .isEqualTo(403);

        String accept = "/shipments/" + shipmentA + "/short-dated-acceptances";
        String body = """
                {"batches": [{"skuCode": "SKU-1", "expiryDate": "2026-09-10"}], "reason": "客戶說可以"}
                """;
        assertThat(status(post(warehouse, accept, body))).as("倉庫不能替貨主決定").isEqualTo(403);
        assertThat(status(post(support, accept, body))).isEqualTo(403);
        assertThat(json(post(ownerStaffA, accept, body)).get("changed").asBoolean())
                .as("沒有不夠新鮮的貨")
                .isFalse();
        assertThat(status(post(ownerStaffA, accept, body.replace("客戶說可以", " "))))
                .isEqualTo(400);
        assertThat(status(
                        post(ownerStaffA, "/shipments/" + createShipment(OWNER_B) + "/short-dated-acceptances", body)))
                .isEqualTo(403);
    }

    private void insertStock(UUID ownerId, String expiryDate, int onHand) {
        jdbcTemplate.update(
                "INSERT INTO stock_quants (id, owner_id, location_id, sku_code, in_date, expiry_date, on_hand_quantity,"
                        + " reserved_quantity, version) VALUES (?, ?, ?, 'SKU-1', DATE '2026-08-01', CAST(? AS DATE), ?, 0, 0)",
                IdGenerator.nextId(),
                ownerId,
                OrderFixtures.LOCATION_ID,
                expiryDate,
                onHand);
    }

    @Test
    @DisplayName("揀貨：只有倉庫人員能領單、確認與接手；領到的單記在自己名下，另一個人要接手才能繼續")
    void onlyWarehouseStaffPicks() {
        UUID shipmentId = createShipment(OWNER_A);
        assertThat(status(post(warehouse, "/waves", releaseBody(shipmentId)))).isEqualTo(200);
        UUID pickingWorkId = IdGenerator.nextId();
        UUID pickTaskId = IdGenerator.nextId();
        UUID locationId = IdGenerator.nextId();
        jdbcTemplate.update(
                "INSERT INTO outbound_picking_works (id, shipment_id, status, version) VALUES (?, ?, 'OPEN', 0)",
                pickingWorkId,
                shipmentId);
        jdbcTemplate.update(
                "INSERT INTO outbound_pick_tasks (id, work_id, order_line_id, move_id, sku_code, source_location_id,"
                        + " requested_quantity, status) VALUES (?, ?, ?, ?, 'SKU-1', ?, 3, 'PENDING')",
                pickTaskId,
                pickingWorkId,
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                locationId);
        String start = "{\"facilityId\": \"" + OrderFixtures.FACILITY_ID + "\"}";
        String current = "/picking-works/current?facilityId=" + OrderFixtures.FACILITY_ID;
        String confirm = "/pick-tasks/" + pickTaskId + "/confirm";
        String scan = "{\"scannedLocationId\": \"" + locationId + "\", \"scannedSkuCode\": \"%s\", \"quantity\": 3}";
        String takeover = "/picking-works/" + pickingWorkId + "/takeover";
        String pause = "/picking-works/" + pickingWorkId + "/pause";
        String reason = "{\"reason\": \"原本的人下班了\"}";

        for (String token : List.of(ownerStaffA, support)) {
            assertThat(status(post(token, "/picking-works/start", start))).isEqualTo(403);
            assertThat(status(get(token, current))).isEqualTo(403);
            assertThat(status(post(token, confirm, scan.formatted("SKU-1")))).isEqualTo(403);
            assertThat(status(post(token, takeover, reason))).isEqualTo(403);
            assertThat(status(post(token, pause, "{}"))).isEqualTo(403);
        }
        assertThat(status(post(warehouse, "/picking-works/start", "{}"))).isEqualTo(400);
        assertThat(json(get(warehouse, current)).get("work").isNull()).isTrue();

        JsonNode started = json(post(warehouse, "/picking-works/start", start)).get("work");
        assertThat(started.get("pickingWorkId").asString()).isEqualTo(pickingWorkId.toString());
        assertThat(started.get("pickerId").asString()).isEqualTo(userId("warehouse"));
        assertThat(started.get("externalOrderNo").asString()).startsWith("EXT-");
        assertThat(json(get(warehouse, current))
                        .get("work")
                        .get("pickingWorkId")
                        .asString())
                .as("重新整理後找回同一張")
                .isEqualTo(pickingWorkId.toString());

        String anotherPicker = logIn("warehouse-2", Role.WAREHOUSE_STAFF, Set.of());
        assertThat(json(post(anotherPicker, "/picking-works/start", start))
                        .get("work")
                        .isNull())
                .as("沒有別的單可以揀")
                .isTrue();
        ResponseEntity<String> notMine = post(anotherPicker, confirm, scan.formatted("SKU-1"));
        assertThat(status(notMine)).isEqualTo(409);
        assertThat(json(notMine).get("code").asString()).isEqualTo("OUTBOUND_PICKING_HELD_BY_ANOTHER_PICKER");
        assertThat(status(post(anotherPicker, takeover, "{\"reason\": \" \"}")))
                .as("接手一定要寫原因")
                .isEqualTo(400);
        assertThat(json(post(anotherPicker, takeover, reason)).get("changed").asBoolean())
                .isTrue();

        ResponseEntity<String> nothingShort = post(anotherPicker, pause, "{}");
        assertThat(status(nothingShort)).as("倉庫人員可以停下，但還有貨要揀").isEqualTo(409);
        assertThat(json(nothingShort).get("code").asString()).isEqualTo("OUTBOUND_PICKING_PICKS_REMAINING");

        ResponseEntity<String> wrongSku = post(anotherPicker, confirm, scan.formatted("SKU-2"));
        assertThat(status(wrongSku)).isEqualTo(422);
        assertThat(json(wrongSku).get("code").asString()).isEqualTo("OUTBOUND_PICKING_WRONG_SKU");
        JsonNode picked = json(post(anotherPicker, confirm, scan.formatted("SKU-1")));
        assertThat(picked.get("status").asString()).isEqualTo("COMPLETED");
        assertThat(picked.get("pickTasks").get(0).get("pickedBy").asString()).isEqualTo(userId("warehouse-2"));
        assertThat(status(post(warehouse, "/pick-tasks/" + UNKNOWN_ID + "/confirm", scan.formatted("SKU-1"))))
                .isEqualTo(404);

        assertThat(jdbcTemplate.queryForList(
                        "SELECT type || ':' || recorded_by FROM outbound_shipment_records"
                                + " WHERE shipment_id = ? AND type LIKE 'PICK%' ORDER BY id",
                        String.class, shipmentId))
                .containsExactly(
                        "PICKING_STARTED:" + userId("warehouse"),
                        "PICKING_TAKEN_OVER:" + userId("warehouse-2"),
                        "PICKED:" + userId("warehouse-2"));
    }

    @Test
    @DisplayName("DLT 只有系統維運人員能看；沒有列在權限表的路徑一律拒絕")
    void limitsRoutesByRole() {
        assertThat(status(get(warehouse, "/demo/dead-letters"))).isEqualTo(403);
        assertThat(status(get(ownerStaffA, "/demo/dead-letters"))).isEqualTo(403);
        // DLT API 只在 dev profile 存在；通過權限檢查後才會是 404。
        assertThat(status(get(support, "/demo/dead-letters"))).isEqualTo(404);
        assertThat(status(get(warehouse, "/path-that-does-not-exist"))).isEqualTo(403);
    }

    @Test
    @DisplayName("移除貨主權限後立即生效，不必等通行證過期")
    void appliesAccessChangesImmediately() {
        assertThat(status(get(ownerStaffA, "/orders/" + orderA))).isEqualTo(200);

        jdbcTemplate.update("DELETE FROM owner_access");

        assertThat(status(get(ownerStaffA, "/orders/" + orderA))).isEqualTo(404);
    }

    private String logIn(String username, Role role, Set<UUID> ownerIds) {
        userStore.save(new User(
                IdGenerator.nextId(), username, username, passwordEncoder.encode(PASSWORD), role, true, ownerIds));
        ResponseEntity<String> login = post(
                null, "/auth/login", jsonMapper.writeValueAsString(Map.of("username", username, "password", PASSWORD)));
        return json(login).get("accessToken").asString();
    }

    private String placeOrder(String accessToken, UUID ownerId, String externalOrderNo) {
        return json(post(accessToken, "/orders", orderBody(ownerId, externalOrderNo)))
                .get("orderId")
                .asString();
    }

    private static String orderBody(UUID ownerId, String externalOrderNo) {
        return """
                {"ownerId": "%s", "externalOrderNo": "%s", "facilityId": "%s", "deliveryMethod": "OWN_FLEET",
                 "shipToZone": "100",
                 "shipToAddress": "測試地址", "promisedDeliveryDate": "2026-08-01",
                 "dispatchBy": "2026-08-01T08:00:00Z", "releasePriority": 50,
                 "lines": [{"skuCode": "SKU-1", "quantity": 1}]}
                """.formatted(ownerId, externalOrderNo, OrderFixtures.FACILITY_ID);
    }

    private UUID createShipment(UUID ownerId) {
        UUID shipmentId = IdGenerator.nextId();
        UUID orderId = IdGenerator.nextId();
        orderStore.save(OrderFixtures.pendingOrder(orderId, ownerId, "SKU-1", 3, PostgreSQLTestConfiguration.NOW));
        createShipmentUsecase.handle(new CreateShipmentCommand(
                shipmentId,
                IdGenerator.nextId(),
                orderId,
                ownerId,
                OrderFixtures.FACILITY_ID,
                List.of(new MovementLine(IdGenerator.nextId(), IdGenerator.nextId(), "SKU-1", 3)),
                PostgreSQLTestConfiguration.NOW.plusSeconds(3600),
                50,
                PostgreSQLTestConfiguration.NOW));
        return shipmentId;
    }

    private static String releaseBody(UUID... shipmentIds) {
        return """
                {"waveId": "00000000-0000-7000-8000-00000000%04d", "facilityId": "%s", "shipmentIds": [%s]}
                """.formatted(
                        shipmentIds.length,
                        OrderFixtures.FACILITY_ID,
                        java.util.Arrays.stream(shipmentIds)
                                .map(id -> "\"" + id + "\"")
                                .collect(java.util.stream.Collectors.joining(", ")));
    }

    private static String receiptBody() {
        return """
                {"receiptId": "00000000-0000-7000-8000-000000000001", "ownerId": "%s", "facilityId": "%s",
                 "locationId": "%s", "sku": "SKU-1", "inDate": "2026-08-01", "expiryDate": "2027-08-01", "quantity": 5}
                """.formatted(OWNER_A, OrderFixtures.FACILITY_ID, OrderFixtures.LOCATION_ID);
    }

    private ResponseEntity<String> cancel(String accessToken, String orderId) {
        return post(accessToken, "/orders/" + orderId + "/cancellation-requests", """
                {"requestId": "00000000-0000-7000-8000-000000000002", "requestedAt": "2026-07-01T08:00:00Z",
                 "reason": "測試取消"}
                """);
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

    private String userId(String username) {
        return jdbcTemplate
                .queryForObject("SELECT id FROM users WHERE username = ?", UUID.class, username)
                .toString();
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    private static int status(ResponseEntity<String> response) {
        return response.getStatusCode().value();
    }

    private List<String> values(ResponseEntity<String> response, String field) {
        assertThat(status(response)).isEqualTo(200);
        return StreamSupport.stream(json(response).spliterator(), false)
                .map(item -> item.get(field).asString())
                .toList();
    }

    private JsonNode json(ResponseEntity<String> response) {
        return jsonMapper.readTree(response.getBody());
    }
}

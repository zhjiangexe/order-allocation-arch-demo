package com.flowzati.archone.bootstrap.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.identity.application.store.UserStore;
import com.flowzati.archone.identity.domain.aggregate.User;
import com.flowzati.archone.identity.domain.enums.Role;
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
                UUID.randomUUID(),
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
                UUID.randomUUID(), username, username, passwordEncoder.encode(PASSWORD), role, true, ownerIds));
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
                {"ownerId": "%s", "externalOrderNo": "%s", "facilityId": "%s", "shipToZone": "100",
                 "shipToAddress": "測試地址", "promisedDeliveryDate": "2026-08-01",
                 "dispatchBy": "2026-08-01T08:00:00Z", "releasePriority": 50,
                 "lines": [{"skuCode": "SKU-1", "quantity": 1}]}
                """.formatted(ownerId, externalOrderNo, OrderFixtures.FACILITY_ID);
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

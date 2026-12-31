package com.flowzati.archone.logisticsdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.identity.application.store.UserStore;
import com.flowzati.archone.identity.domain.aggregate.User;
import com.flowzati.archone.identity.domain.enums.Role;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.MovementLine;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.testsupport.OrderFixtures;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import com.flowzati.archone.testsupport.SitDatabase;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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

/** 從 HTTP 登入開始，驗證物流商建檔的規則、權限與紀錄，以及訂單指定怎麼送之後出貨單帶著同一份資料。 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
@DisplayName("物流商建檔 API，以及訂單指定怎麼送")
class CarrierApiIntegrationTest {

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

    private String warehouse;
    private String ownerStaffA;

    @BeforeEach
    void setUp() {
        OrderFixtures.seedCatalog(jdbcTemplate, OrderFixtures.OWNER_ID, "SKU-1");
        warehouse = logIn("warehouse", Role.WAREHOUSE_STAFF, Set.of());
        ownerStaffA = logIn("owner-a", Role.OWNER_STAFF, Set.of(OrderFixtures.OWNER_ID));
    }

    @AfterEach
    void clearDatabase() {
        SitDatabase.clear(jdbcTemplate);
    }

    @Test
    @DisplayName("新增的物流商是啟用的並留下紀錄；代碼不能重複")
    void createsCarrier() {
        ResponseEntity<String> created = post(warehouse, "/carriers", body("SWIFT", "迅捷貨運", true, false));
        assertThat(status(created)).isEqualTo(200);
        String carrierId = field(created, "carrierId");
        assertThat(json(created).get("disabled").asBoolean()).isFalse();

        JsonNode listed = json(get(warehouse, "/carriers"));
        assertThat(listed).hasSize(1);
        assertThat(listed.get(0).get("code").asString()).isEqualTo("SWIFT");
        assertThat(listed.get(0).get("weightRequired").asBoolean()).isTrue();
        assertThat(listed.get(0).get("sharedTrackingNoAllowed").asBoolean()).isFalse();

        JsonNode records = json(get(warehouse, "/carriers/" + carrierId + "/records"));
        assertThat(records).hasSize(1);
        assertThat(records.get(0).get("before").isNull()).isTrue();
        assertThat(records.get(0).get("after").get("name").asString()).isEqualTo("迅捷貨運");
        assertThat(records.get(0).get("userId").asString()).isEqualTo(userId("warehouse"));

        ResponseEntity<String> duplicate = post(warehouse, "/carriers", body("SWIFT", "重複", false, false));
        assertThat(status(duplicate)).isEqualTo(409);
        assertThat(field(duplicate, "code")).isEqualTo("CATALOG_CARRIER_CODE_EXISTS");
        assertThat(count("carriers")).isEqualTo(1);
        assertThat(count("carrier_records")).isEqualTo(1);
    }

    @Test
    @DisplayName("修改要寫原因，紀錄留下改之前與之後；內容沒有變就不留紀錄；停用也是一次修改")
    void updatesCarrier() {
        String carrierId = createCarrier("SWIFT");
        String other = createCarrier("ISLAND");
        String path = "/carriers/" + carrierId;

        assertThat(status(put(warehouse, path, updateBody("SWIFT", "新名字", true, false, false, null))))
                .as("沒有原因")
                .isEqualTo(400);
        assertThat(status(put(warehouse, path, updateBody("SWIFT", "SWIFT", false, false, false, "沒有變"))))
                .isEqualTo(200);
        assertThat(count("carrier_records WHERE carrier_id = '" + carrierId + "'"))
                .as("內容沒有變")
                .isEqualTo(1);

        ResponseEntity<String> duplicate =
                put(warehouse, path, updateBody("ISLAND", "SWIFT", false, false, false, "撞代碼"));
        assertThat(status(duplicate)).isEqualTo(409);
        assertThat(field(duplicate, "code")).isEqualTo("CATALOG_CARRIER_CODE_EXISTS");

        ResponseEntity<String> disabled = put(warehouse, path, updateBody("SWIFT", "迅捷貨運", true, true, true, "合約到期"));
        assertThat(status(disabled)).isEqualTo(200);
        assertThat(json(disabled).get("disabled").asBoolean()).isTrue();

        JsonNode records = json(get(warehouse, path + "/records"));
        assertThat(records).hasSize(2);
        JsonNode latest = records.get(0);
        assertThat(latest.get("reason").asString()).isEqualTo("合約到期");
        assertThat(latest.get("before").get("name").asString()).isEqualTo("SWIFT");
        assertThat(latest.get("before").get("disabled").asBoolean()).isFalse();
        assertThat(latest.get("before").get("weightRequired").asBoolean()).isFalse();
        assertThat(latest.get("after").get("name").asString()).isEqualTo("迅捷貨運");
        assertThat(latest.get("after").get("disabled").asBoolean()).isTrue();
        assertThat(latest.get("after").get("weightRequired").asBoolean()).isTrue();
        assertThat(latest.get("after").get("sharedTrackingNoAllowed").asBoolean())
                .isTrue();
        assertThat(count("carrier_records WHERE carrier_id = '" + other + "'")).isEqualTo(1);

        ResponseEntity<String> unknown =
                put(warehouse, "/carriers/" + IdGenerator.nextId(), updateBody("X", "X", false, false, false, "不存在"));
        assertThat(status(unknown)).isEqualTo(404);
        assertThat(field(unknown, "code")).isEqualTo("CATALOG_CARRIER_NOT_FOUND");
    }

    @Test
    @DisplayName("下單一定要說怎麼送；交給物流商要指定哪一家，而且那一家存在、沒有停用")
    void ordersMustSayHowTheyAreDelivered() {
        String carrierId = createCarrier("SWIFT");
        String disabledId = createCarrier("OLDLINE");
        assertThat(status(put(
                        warehouse,
                        "/carriers/" + disabledId,
                        updateBody("OLDLINE", "OLDLINE", false, false, true, "停用"))))
                .isEqualTo(200);

        assertThat(status(placeOrder("NO-METHOD", null, null))).as("沒有說怎麼送").isEqualTo(400);
        assertThat(status(placeOrder("NO-CARRIER", "CARRIER", null)))
                .as("交給物流商卻沒有指定哪一家")
                .isEqualTo(400);
        assertThat(status(placeOrder("EXTRA-CARRIER", "OWN_FLEET", carrierId)))
                .as("自己的車卻指定了物流商")
                .isEqualTo(400);
        for (String unavailable : List.of(IdGenerator.nextId().toString(), disabledId)) {
            ResponseEntity<String> rejected = placeOrder("UNAVAILABLE", "CARRIER", unavailable);
            assertThat(status(rejected)).isEqualTo(422);
            assertThat(field(rejected, "code")).isEqualTo("ORDER_CARRIER_NOT_AVAILABLE");
        }
        assertThat(count("orders")).isZero();
        assertThat(count("order_records")).isZero();

        ResponseEntity<String> byCarrier = placeOrder("BY-CARRIER", "CARRIER", carrierId);
        assertThat(status(byCarrier)).isEqualTo(200);
        JsonNode order = json(get(ownerStaffA, "/orders/" + field(byCarrier, "orderId")));
        assertThat(order.get("deliveryMethod").asString()).isEqualTo("CARRIER");
        assertThat(order.get("carrierId").asString()).isEqualTo(carrierId);

        ResponseEntity<String> pickup = placeOrder("PICKUP", "OWNER_PICKUP", null);
        assertThat(status(pickup)).isEqualTo(200);
        JsonNode pickupOrder = json(get(ownerStaffA, "/orders/" + field(pickup, "orderId")));
        assertThat(pickupOrder.get("deliveryMethod").asString()).isEqualTo("OWNER_PICKUP");
        assertThat(pickupOrder.get("carrierId").isNull()).isTrue();
    }

    @Test
    @DisplayName("出貨單建立時記下訂單指定的怎麼送；之後停用物流商不影響已經收下的單")
    void shipmentCarriesTheOrdersDelivery() {
        String carrierId = createCarrier("SWIFT");
        String byCarrier = field(placeOrder("BY-CARRIER", "CARRIER", carrierId), "orderId");
        String ownFleet = field(placeOrder("OWN-FLEET", "OWN_FLEET", null), "orderId");
        assertThat(status(put(
                        warehouse, "/carriers/" + carrierId, updateBody("SWIFT", "SWIFT", false, false, true, "停用"))))
                .isEqualTo(200);

        createShipment(byCarrier);
        createShipment(ownFleet);

        JsonNode queue = json(get(warehouse, "/shipments?facilityId=" + OrderFixtures.FACILITY_ID));
        assertThat(queue).hasSize(2);
        Map<String, JsonNode> byOrderNo = new LinkedHashMap<>();
        queue.forEach(entry -> byOrderNo.put(entry.get("externalOrderNo").asString(), entry));
        assertThat(byOrderNo.get("BY-CARRIER").get("deliveryMethod").asString()).isEqualTo("CARRIER");
        assertThat(byOrderNo.get("BY-CARRIER").get("carrierId").asString()).isEqualTo(carrierId);
        assertThat(byOrderNo.get("OWN-FLEET").get("deliveryMethod").asString()).isEqualTo("OWN_FLEET");
        assertThat(byOrderNo.get("OWN-FLEET").get("carrierId").isNull()).isTrue();
    }

    @Test
    @DisplayName("只有倉庫人員能新增和修改；系統維運人員能查看紀錄；登入的人都能看物流商清單")
    void restrictsAccess() {
        String support = logIn("support", Role.SYSTEM_SUPPORT, Set.of());
        String carrier = "/carriers/" + createCarrier("SWIFT");

        for (String accessToken : List.of(ownerStaffA, support)) {
            assertThat(status(post(accessToken, "/carriers", "{}"))).isEqualTo(403);
            assertThat(status(put(accessToken, carrier, "{}"))).isEqualTo(403);
            assertThat(status(get(accessToken, "/carriers"))).isEqualTo(200);
        }
        assertThat(status(get(support, carrier + "/records"))).isEqualTo(200);
        assertThat(status(get(ownerStaffA, carrier + "/records"))).isEqualTo(403);
        assertThat(status(get(null, "/carriers"))).isEqualTo(401);
        assertThat(status(get(null, carrier + "/records"))).isEqualTo(401);
    }

    @Test
    @DisplayName("紀錄不能修改或刪除")
    void keepsRecords() {
        createCarrier("SWIFT");

        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE carrier_records SET reason = '改掉'"))
                .hasMessageContaining("only accepts new rows");
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM carrier_records"))
                .hasMessageContaining("only accepts new rows");
    }

    private String createCarrier(String code) {
        ResponseEntity<String> created = post(warehouse, "/carriers", body(code, code, false, false));
        assertThat(status(created)).isEqualTo(200);
        return field(created, "carrierId");
    }

    private void createShipment(String orderId) {
        createShipmentUsecase.handle(new CreateShipmentCommand(
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                UUID.fromString(orderId),
                OrderFixtures.OWNER_ID,
                OrderFixtures.FACILITY_ID,
                List.of(new MovementLine(IdGenerator.nextId(), IdGenerator.nextId(), "SKU-1", 1)),
                PostgreSQLTestConfiguration.NOW.plusSeconds(3600),
                50,
                PostgreSQLTestConfiguration.NOW));
    }

    private ResponseEntity<String> placeOrder(String externalOrderNo, String deliveryMethod, String carrierId) {
        Map<String, Object> order = new LinkedHashMap<>();
        order.put("ownerId", OrderFixtures.OWNER_ID);
        order.put("externalOrderNo", externalOrderNo);
        order.put("facilityId", OrderFixtures.FACILITY_ID);
        order.put("shipToZone", "100");
        order.put("shipToAddress", "測試地址");
        order.put("promisedDeliveryDate", "2026-08-01");
        order.put("dispatchBy", "2026-08-01T08:00:00Z");
        order.put("releasePriority", 50);
        order.put("lines", List.of(Map.of("skuCode", "SKU-1", "quantity", 1)));
        if (deliveryMethod != null) {
            order.put("deliveryMethod", deliveryMethod);
        }
        if (carrierId != null) {
            order.put("carrierId", carrierId);
        }
        return post(ownerStaffA, "/orders", jsonMapper.writeValueAsString(order));
    }

    private String body(String code, String name, boolean weightRequired, boolean sharedTrackingNoAllowed) {
        return jsonMapper.writeValueAsString(Map.of(
                "code", code,
                "name", name,
                "weightRequired", weightRequired,
                "sharedTrackingNoAllowed", sharedTrackingNoAllowed));
    }

    private String updateBody(
            String code,
            String name,
            boolean weightRequired,
            boolean sharedTrackingNoAllowed,
            boolean disabled,
            String reason) {
        Map<String, Object> carrier = new LinkedHashMap<>();
        carrier.put("code", code);
        carrier.put("name", name);
        carrier.put("weightRequired", weightRequired);
        carrier.put("sharedTrackingNoAllowed", sharedTrackingNoAllowed);
        carrier.put("disabled", disabled);
        if (reason != null) {
            carrier.put("reason", reason);
        }
        return jsonMapper.writeValueAsString(carrier);
    }

    private String userId(String username) {
        return jdbcTemplate
                .queryForObject("SELECT id FROM users WHERE username = ?", UUID.class, username)
                .toString();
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

    private ResponseEntity<String> get(String accessToken, String path) {
        return exchange(HttpMethod.GET, accessToken, path, null);
    }

    private ResponseEntity<String> post(String accessToken, String path, String body) {
        return exchange(HttpMethod.POST, accessToken, path, body);
    }

    private ResponseEntity<String> put(String accessToken, String path, String body) {
        return exchange(HttpMethod.PUT, accessToken, path, body);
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

package com.flowzati.archone.logisticsdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.foundation.identity.IdGenerator;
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

/** 從 HTTP 登入開始，驗證新增與修改倉庫、儲位、貨主的規則、權限與紀錄。 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
@DisplayName("倉庫、儲位與貨主建檔 API")
class WarehouseSetupApiIntegrationTest {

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
    @DisplayName("新倉庫有第一個儲位後開通收貨與出貨；第二個儲位不再重複開通，也不改變原本的設定")
    void opensOperationsWithTheFirstLocation() {
        String facilityId = createFacility("WH-NEW");
        assertThat(count("stock_operation_types WHERE facility_id = '" + facilityId + "'"))
                .isZero();

        String first = createLocation(facilityId, "A-01");
        createLocation(facilityId, "A-02");

        assertThat(jdbcTemplate.queryForList("""
                SELECT type.code, origin.usage AS origin, target.usage AS target,
                       CASE WHEN origin.usage = 'INTERNAL' THEN origin.id ELSE target.id END::text AS location_id
                  FROM stock_operation_types type
                  JOIN stock_locations origin ON origin.id = type.default_from_location_id
                  JOIN stock_locations target ON target.id = type.default_to_location_id
                 WHERE type.facility_id = ?
                 ORDER BY type.code
                """, UUID.fromString(facilityId)))
                .containsExactly(
                        Map.of("code", "INBOUND", "origin", "SUPPLIER", "target", "INTERNAL", "location_id", first),
                        Map.of("code", "OUTBOUND", "origin", "INTERNAL", "target", "CUSTOMER", "location_id", first));
        assertThat(json(get(warehouse, "/facilities/" + facilityId + "/locations")))
                .extracting(location -> location.get("code").asString())
                .containsExactly("A-01", "A-02");
    }

    @Test
    @DisplayName("沒有儲位的倉庫不能分配給貨主，貨主也不會建立；補上儲位後就可以，並能接受訂單")
    void requiresLocationBeforeAssigningFacility() {
        String facilityId = createFacility("WH-NEW");

        ResponseEntity<String> rejected = createOwner("OWNER-NEW", List.of(facilityId));
        assertThat(status(rejected)).isEqualTo(422);
        assertThat(field(rejected, "code")).isEqualTo("CATALOG_FACILITY_HAS_NO_LOCATION");
        assertThat(count("owners WHERE code = 'OWNER-NEW'")).isZero();
        assertThat(count("owner_records")).isZero();

        ResponseEntity<String> unknown =
                createOwner("OWNER-NEW", List.of(IdGenerator.nextId().toString()));
        assertThat(status(unknown)).isEqualTo(404);
        assertThat(field(unknown, "code")).isEqualTo("CATALOG_FACILITY_NOT_FOUND");

        createLocation(facilityId, "A-01");
        ResponseEntity<String> created = createOwner("OWNER-NEW", List.of(facilityId));
        assertThat(status(created)).isEqualTo(200);
        String ownerId = field(created, "ownerId");
        assertThat(json(get(warehouse, "/owners/" + ownerId + "/facilities")))
                .extracting(facility -> facility.get("facilityId").asString())
                .containsExactly(facilityId);

        assertThat(status(post(warehouse, "/owners/" + ownerId + "/products", """
                        {"productCode": "P-NEW", "name": "新商品", "temperatureZone": "AMBIENT", "hasExpiryDate": false,
                         "skus": [{"skuCode": "NEW-1", "specName": "單一規格", "weightGram": 100}]}
                        """)))
                .isEqualTo(200);
        assertThat(status(post(warehouse, "/orders", """
                        {"ownerId": "%s", "externalOrderNo": "FIRST", "facilityId": "%s", "deliveryMethod": "OWN_FLEET",
                 "shipToZone": "100",
                         "shipToAddress": "測試地址", "promisedDeliveryDate": "2026-08-01",
                         "dispatchBy": "2026-08-01T08:00:00Z", "releasePriority": 50,
                         "lines": [{"skuCode": "NEW-1", "quantity": 1}]}
                        """.formatted(ownerId, facilityId))))
                .isEqualTo(200);
    }

    @Test
    @DisplayName("倉庫清單包含還沒有分配給貨主的；修改要填原因，紀錄保留改前與改後，沒有改變就不留紀錄")
    void updatesFacility() {
        String facilityId = createFacility("WH-NEW");
        assertThat(json(get(warehouse, "/facilities")))
                .extracting(facility -> facility.get("facilityId").asString())
                .contains(facilityId);
        String path = "/facilities/" + facilityId;

        assertThat(status(put(warehouse, path, body("WH-NEW", "新名稱", " ")))).isEqualTo(400);
        assertThat(status(put(warehouse, path, body("WH-NEW", "WH-NEW", "確認")))).isEqualTo(200);
        assertThat(count("facility_records")).isEqualTo(1);
        assertThat(status(put(warehouse, path, body("WH-NORTH", "北區倉", "正式命名"))))
                .isEqualTo(200);

        JsonNode records = json(get(warehouse, path + "/records"));
        assertThat(records.size()).isEqualTo(2);
        JsonNode updated = records.get(0);
        assertThat(updated.get("before").get("code").asString()).isEqualTo("WH-NEW");
        assertThat(updated.get("after").get("code").asString()).isEqualTo("WH-NORTH");
        assertThat(updated.get("after").get("name").asString()).isEqualTo("北區倉");
        assertThat(updated.get("reason").asString()).isEqualTo("正式命名");
        assertThat(updated.get("userId").asString()).isEqualTo(userId("warehouse"));
        assertThat(records.get(1).get("before").isNull()).isTrue();

        createFacility("WH-OTHER");
        for (ResponseEntity<String> duplicate : List.of(
                post(warehouse, "/facilities", body("WH-NORTH", "重複", null)),
                put(warehouse, path, body("WH-OTHER", "重複", "測試")))) {
            assertThat(status(duplicate)).isEqualTo(409);
            assertThat(field(duplicate, "code")).isEqualTo("CATALOG_FACILITY_CODE_EXISTS");
        }
        assertThat(status(put(warehouse, "/facilities/" + IdGenerator.nextId(), body("WH-X", "沒有這座", "測試"))))
                .isEqualTo(404);
    }

    @Test
    @DisplayName("儲位代碼只在同一座倉庫內不能重複；修改保留紀錄，不能從別座倉庫的網址修改")
    void maintainsLocations() {
        String north = createFacility("WH-NORTH");
        String south = createFacility("WH-SOUTH");
        String northLocation = createLocation(north, "A-01");
        createLocation(north, "A-02");
        createLocation(south, "A-01");
        String path = "/facilities/" + north + "/locations/" + northLocation;

        for (ResponseEntity<String> duplicate : List.of(
                post(warehouse, "/facilities/" + north + "/locations", body("A-01", "重複", null)),
                put(warehouse, path, body("A-02", "重複", "測試")))) {
            assertThat(status(duplicate)).isEqualTo(409);
            assertThat(field(duplicate, "code")).isEqualTo("INVENTORY_STOCK_LOCATION_CODE_EXISTS");
        }

        assertThat(status(put(warehouse, path, body("A-01", "靠門口第一格", "")))).isEqualTo(400);
        assertThat(status(put(warehouse, path, body("A-01", "靠門口第一格", "方便辨認")))).isEqualTo(200);
        assertThat(status(put(warehouse, path, body("A-01", "靠門口第一格", "再存一次")))).isEqualTo(200);
        JsonNode records = json(get(warehouse, path + "/records"));
        assertThat(records.size()).isEqualTo(2);
        assertThat(records.get(0).get("before").get("name").asString()).isEqualTo("A-01");
        assertThat(records.get(0).get("after").get("name").asString()).isEqualTo("靠門口第一格");

        String otherFacilityPath = path.replace(north, south);
        assertThat(status(put(warehouse, otherFacilityPath, body("A-09", "走錯倉庫", "測試"))))
                .isEqualTo(404);
        assertThat(status(get(warehouse, otherFacilityPath + "/records"))).isEqualTo(404);

        ResponseEntity<String> unknownFacility =
                post(warehouse, "/facilities/" + IdGenerator.nextId() + "/locations", body("A-01", "沒有這座倉庫", null));
        assertThat(status(unknownFacility)).isEqualTo(404);
        assertThat(field(unknownFacility, "code")).isEqualTo("INVENTORY_FACILITY_NOT_FOUND");
    }

    @Test
    @DisplayName("一次修改貨主的名稱與能用的倉庫只留一筆紀錄；已經有訂單的倉庫不能取消，整次修改都不生效")
    void updatesOwnerFacilities() {
        String facilityId = createFacility("WH-NEW");
        createLocation(facilityId, "A-01");
        String path = "/owners/" + OrderFixtures.OWNER_ID;
        String used = OrderFixtures.FACILITY_ID.toString();
        String unused = OrderFixtures.OTHER_FACILITY_ID.toString();
        assertThat(status(post(warehouse, "/orders", """
                        {"ownerId": "%s", "externalOrderNo": "USED", "facilityId": "%s", "deliveryMethod": "OWN_FLEET",
                 "shipToZone": "100",
                         "shipToAddress": "測試地址", "promisedDeliveryDate": "2026-08-01",
                         "dispatchBy": "2026-08-01T08:00:00Z", "releasePriority": 50,
                         "lines": [{"skuCode": "SKU-1", "quantity": 1}]}
                        """.formatted(OrderFixtures.OWNER_ID, used))))
                .isEqualTo(200);

        assertThat(status(put(warehouse, path, ownerBody("OWNER-A", "甲公司", List.of(facilityId, used), "換倉"))))
                .isEqualTo(200);
        assertThat(status(put(warehouse, path, ownerBody("OWNER-A", "甲公司", List.of(used, facilityId), "順序不同"))))
                .isEqualTo(200);
        JsonNode records = json(get(warehouse, path + "/records"));
        assertThat(records.size()).isOne();
        assertThat(texts(records.get(0).get("before").get("facilityIds"))).containsExactlyInAnyOrder(used, unused);
        assertThat(texts(records.get(0).get("after").get("facilityIds"))).containsExactlyInAnyOrder(used, facilityId);

        ResponseEntity<String> rejected = put(warehouse, path, ownerBody("OWNER-A", "改名", List.of(facilityId), "不再使用"));
        assertThat(status(rejected)).isEqualTo(422);
        assertThat(field(rejected, "code")).isEqualTo("CATALOG_FACILITY_IN_USE");
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT name FROM owners WHERE id = ?", String.class, OrderFixtures.OWNER_ID))
                .isEqualTo("甲公司");
        assertThat(count("owner_records")).isEqualTo(1);
    }

    @Test
    @DisplayName("只有倉庫人員能新增和修改；系統維運人員能查看；貨主人員不能查看倉庫清單與紀錄")
    void restrictsAccess() {
        String support = logIn("support", Role.SYSTEM_SUPPORT, Set.of());
        String facility = "/facilities/" + OrderFixtures.FACILITY_ID;
        String location = facility + "/locations/" + OrderFixtures.LOCATION_ID;
        String owner = "/owners/" + OrderFixtures.OWNER_ID;

        for (String accessToken : List.of(ownerStaffA, support)) {
            for (String path : List.of("/facilities", facility + "/locations", "/owners")) {
                assertThat(status(post(accessToken, path, "{}"))).as(path).isEqualTo(403);
            }
            for (String path : List.of(facility, location, owner)) {
                assertThat(status(put(accessToken, path, "{}"))).as(path).isEqualTo(403);
            }
        }
        for (String path : List.of("/facilities", facility + "/records", location + "/records", owner + "/records")) {
            assertThat(status(get(support, path))).as(path).isEqualTo(200);
            assertThat(status(get(ownerStaffA, path))).as(path).isEqualTo(403);
            assertThat(status(get(null, path))).as(path).isEqualTo(401);
        }
    }

    @Test
    @DisplayName("紀錄不能修改或刪除")
    void keepsRecords() {
        String facilityId = createFacility("WH-NEW");
        createLocation(facilityId, "A-01");
        assertThat(status(createOwner("OWNER-NEW", List.of(facilityId)))).isEqualTo(200);

        for (String table : List.of("facility_records", "stock_location_records", "owner_records")) {
            assertThatThrownBy(() -> jdbcTemplate.update("UPDATE " + table + " SET reason = '改掉'"))
                    .as(table)
                    .hasMessageContaining("only accepts new rows");
            assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM " + table))
                    .as(table)
                    .hasMessageContaining("only accepts new rows");
        }
    }

    private String createFacility(String code) {
        ResponseEntity<String> created = post(warehouse, "/facilities", body(code, code, null));
        assertThat(status(created)).isEqualTo(200);
        return field(created, "facilityId");
    }

    private String createLocation(String facilityId, String code) {
        ResponseEntity<String> created =
                post(warehouse, "/facilities/" + facilityId + "/locations", body(code, code, null));
        assertThat(status(created)).isEqualTo(200);
        return field(created, "locationId");
    }

    private ResponseEntity<String> createOwner(String code, List<String> facilityIds) {
        return post(warehouse, "/owners", ownerBody(code, code, facilityIds, null));
    }

    private String body(String code, String name, String reason) {
        return reason == null
                ? jsonMapper.writeValueAsString(Map.of("code", code, "name", name))
                : jsonMapper.writeValueAsString(Map.of("code", code, "name", name, "reason", reason));
    }

    private String ownerBody(String code, String name, List<String> facilityIds, String reason) {
        return reason == null
                ? jsonMapper.writeValueAsString(Map.of("code", code, "name", name, "facilityIds", facilityIds))
                : jsonMapper.writeValueAsString(
                        Map.of("code", code, "name", name, "facilityIds", facilityIds, "reason", reason));
    }

    private static List<String> texts(JsonNode values) {
        return values.valueStream().map(JsonNode::asString).toList();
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

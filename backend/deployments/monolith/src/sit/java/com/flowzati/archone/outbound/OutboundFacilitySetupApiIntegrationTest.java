package com.flowzati.archone.outbound;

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

/** 從 HTTP 登入開始，驗證門口建檔、倉庫出貨設定與班車的規則、權限與紀錄。 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
@DisplayName("門口建檔、倉庫出貨設定與班車 API")
class OutboundFacilitySetupApiIntegrationTest {

    private static final String PASSWORD = "password";
    private static final String FACILITY = "/facilities/" + OrderFixtures.FACILITY_ID;
    private static final String DOORS = FACILITY + "/dock-doors";
    private static final String LOADS = FACILITY + "/outbound-loads";
    private static final String SETTINGS = FACILITY + "/outbound-settings";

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
    @DisplayName("新增的門口是啟用的並留下紀錄；同一座倉庫的代碼不能重複，別座倉庫可以")
    void createsDockDoor() {
        ResponseEntity<String> created = post(warehouse, DOORS, body("DOOR-1", "一號門"));
        assertThat(status(created)).isEqualTo(200);
        assertThat(json(created).get("disabled").asBoolean()).isFalse();
        createDockDoor("DOOR-0");

        JsonNode listed = json(get(warehouse, DOORS));
        assertThat(listed).hasSize(2);
        assertThat(listed.get(0).get("code").asString()).as("依代碼排序").isEqualTo("DOOR-0");

        JsonNode records = json(get(warehouse, DOORS + "/" + field(created, "dockDoorId") + "/records"));
        assertThat(records).hasSize(1);
        assertThat(records.get(0).get("before").isNull()).isTrue();
        assertThat(records.get(0).get("after").get("name").asString()).isEqualTo("一號門");
        assertThat(records.get(0).get("userId").asString()).isEqualTo(userId("warehouse"));

        ResponseEntity<String> duplicate = post(warehouse, DOORS, body("DOOR-1", "重複"));
        assertThat(status(duplicate)).isEqualTo(409);
        assertThat(field(duplicate, "code")).isEqualTo("OUTBOUND_DOCK_DOOR_CODE_EXISTS");
        assertThat(count("outbound_dock_door_records")).isEqualTo(2);

        UUID otherFacility = otherFacility();
        assertThat(status(post(warehouse, "/facilities/" + otherFacility + "/dock-doors", body("DOOR-1", "別座倉庫"))))
                .isEqualTo(200);
        assertThat(status(post(warehouse, "/facilities/" + IdGenerator.nextId() + "/dock-doors", body("X", "X"))))
                .as("倉庫不存在")
                .isEqualTo(400);
    }

    @Test
    @DisplayName("修改門口要寫原因，紀錄留下改之前與之後；內容沒有變就不留紀錄；從別座倉庫找不到這個門口")
    void updatesDockDoor() {
        String dockDoorId = createDockDoor("DOOR-1");
        createDockDoor("DOOR-2");
        String path = DOORS + "/" + dockDoorId;

        assertThat(status(put(warehouse, path, updateBody("DOOR-1", "新名字", false, null))))
                .as("沒有原因")
                .isEqualTo(400);
        assertThat(status(put(warehouse, path, updateBody("DOOR-1", "DOOR-1", false, "沒有變"))))
                .isEqualTo(200);
        assertThat(json(get(warehouse, path + "/records"))).as("內容沒有變").hasSize(1);

        ResponseEntity<String> duplicate = put(warehouse, path, updateBody("DOOR-2", "DOOR-1", false, "撞代碼"));
        assertThat(status(duplicate)).isEqualTo(409);
        assertThat(field(duplicate, "code")).isEqualTo("OUTBOUND_DOCK_DOOR_CODE_EXISTS");

        ResponseEntity<String> disabled = put(warehouse, path, updateBody("DOOR-1", "一號門", true, "鐵捲門故障"));
        assertThat(status(disabled)).isEqualTo(200);
        assertThat(json(disabled).get("disabled").asBoolean()).isTrue();
        JsonNode latest = json(get(warehouse, path + "/records")).get(0);
        assertThat(latest.get("reason").asString()).isEqualTo("鐵捲門故障");
        assertThat(latest.get("before").get("name").asString()).isEqualTo("DOOR-1");
        assertThat(latest.get("before").get("disabled").asBoolean()).isFalse();
        assertThat(latest.get("after").get("name").asString()).isEqualTo("一號門");
        assertThat(latest.get("after").get("disabled").asBoolean()).isTrue();

        String fromOtherFacility = "/facilities/" + otherFacility() + "/dock-doors/" + dockDoorId;
        ResponseEntity<String> notFound = put(warehouse, fromOtherFacility, updateBody("X", "X", false, "別座倉庫"));
        assertThat(status(notFound)).isEqualTo(404);
        assertThat(field(notFound, "code")).isEqualTo("OUTBOUND_DOCK_DOOR_NOT_FOUND");
        assertThat(status(get(warehouse, fromOtherFacility + "/records"))).isEqualTo(404);
    }

    @Test
    @DisplayName("沒有改過的倉庫預設要集貨；修改要寫原因並留下紀錄，內容沒有變就不留；各倉庫分開")
    void changesOutboundSettings() {
        assertThat(json(get(warehouse, SETTINGS)).get("stagingRequired").asBoolean())
                .isTrue();
        assertThat(json(get(warehouse, SETTINGS + "/records"))).isEmpty();

        assertThat(status(put(warehouse, SETTINGS, settings(false, null))))
                .as("沒有原因")
                .isEqualTo(400);
        assertThat(status(put(warehouse, SETTINGS, settings(true, "沒有變")))).isEqualTo(200);
        assertThat(json(get(warehouse, SETTINGS + "/records"))).as("內容沒有變").isEmpty();

        ResponseEntity<String> changed = put(warehouse, SETTINGS, settings(false, "包裝台就在門口"));
        assertThat(status(changed)).isEqualTo(200);
        assertThat(json(changed).get("stagingRequired").asBoolean()).isFalse();
        assertThat(json(get(warehouse, SETTINGS)).get("stagingRequired").asBoolean())
                .isFalse();
        JsonNode records = json(get(warehouse, SETTINGS + "/records"));
        assertThat(records).hasSize(1);
        assertThat(records.get(0).get("before").get("stagingRequired").asBoolean())
                .isTrue();
        assertThat(records.get(0).get("after").get("stagingRequired").asBoolean())
                .isFalse();
        assertThat(records.get(0).get("reason").asString()).isEqualTo("包裝台就在門口");
        assertThat(records.get(0).get("userId").asString()).isEqualTo(userId("warehouse"));

        String other = "/facilities/" + otherFacility() + "/outbound-settings";
        assertThat(json(get(warehouse, other)).get("stagingRequired").asBoolean())
                .isTrue();
        assertThat(status(put(
                        warehouse,
                        "/facilities/" + IdGenerator.nextId() + "/outbound-settings",
                        settings(false, "倉庫不存在"))))
                .isEqualTo(400);
    }

    @Test
    @DisplayName("開班車：交給物流商一定要選哪一家，其他方式不能選；換門口要寫原因；別座倉庫找不到這班車")
    void opensAndChangesALoad() {
        String door1 = createDockDoor("DOOR-1");
        String door2 = createDockDoor("DOOR-2");
        String loadId = IdGenerator.nextId().toString();

        assertThat(status(post(warehouse, LOADS, load(loadId, "CARRIER", door1))))
                .as("沒有選物流商")
                .isEqualTo(400);
        ResponseEntity<String> opened = post(warehouse, LOADS, load(loadId, "OWN_FLEET", door1));
        assertThat(status(opened)).isEqualTo(200);
        assertThat(json(opened).get("changed").asBoolean()).isTrue();
        assertThat(json(post(warehouse, LOADS, load(loadId, "OWN_FLEET", door1)))
                        .get("changed")
                        .asBoolean())
                .as("重送")
                .isFalse();

        String path = LOADS + "/" + loadId;
        assertThat(status(put(warehouse, path, loadChange(door2, null))))
                .as("沒有原因")
                .isEqualTo(400);
        assertThat(status(put(warehouse, path, loadChange(door2, "一號門故障")))).isEqualTo(200);
        JsonNode listed = json(get(warehouse, LOADS));
        assertThat(listed).hasSize(1);
        assertThat(listed.get(0).get("dockDoorCode").asString()).isEqualTo("DOOR-2");
        assertThat(listed.get(0).get("shipments")).isEmpty();
        JsonNode records = json(get(warehouse, path + "/records"));
        assertThat(records).hasSize(2);
        assertThat(records.get(0).get("dockDoorCodeBefore").asString()).isEqualTo("DOOR-1");
        assertThat(records.get(0).get("reason").asString()).isEqualTo("一號門故障");
        assertThat(records.get(0).get("userId").asString()).isEqualTo(userId("warehouse"));

        ResponseEntity<String> notFound = put(
                warehouse, "/facilities/" + otherFacility() + "/outbound-loads/" + loadId, loadChange(door2, "別座倉庫"));
        assertThat(status(notFound)).isEqualTo(404);
        assertThat(field(notFound, "code")).isEqualTo("OUTBOUND_LOAD_NOT_FOUND");
    }

    @Test
    @DisplayName("只有倉庫人員能修改；系統維運人員只能查看；貨主人員都看不到")
    void restrictsAccess() {
        String support = logIn("support", Role.SYSTEM_SUPPORT, Set.of());
        String door = DOORS + "/" + createDockDoor("DOOR-1");

        String loadId = IdGenerator.nextId().toString();
        assertThat(status(post(warehouse, LOADS, load(loadId, "OWN_FLEET", createDockDoor("DOOR-2")))))
                .isEqualTo(200);
        String load = LOADS + "/" + loadId;
        String staging = FACILITY + "/cartons/CTN0000000001/staging";

        for (String accessToken : List.of(ownerStaffA, support)) {
            for (String path : List.of(LOADS, load + "/shipments", load + "/shipment-removals", staging)) {
                assertThat(status(post(accessToken, path, "{}"))).as(path).isEqualTo(403);
            }
            assertThat(status(put(accessToken, load, "{}"))).isEqualTo(403);
            assertThat(status(get(accessToken, staging))).isEqualTo(403);
            assertThat(status(post(accessToken, DOORS, "{}"))).isEqualTo(403);
            assertThat(status(put(accessToken, door, "{}"))).isEqualTo(403);
            assertThat(status(put(accessToken, SETTINGS, "{}"))).isEqualTo(403);
        }
        for (String path :
                List.of(DOORS, door + "/records", SETTINGS, SETTINGS + "/records", LOADS, load + "/records")) {
            assertThat(status(get(support, path))).as(path).isEqualTo(200);
            assertThat(status(get(ownerStaffA, path))).as(path).isEqualTo(403);
            assertThat(status(get(null, path))).as(path).isEqualTo(401);
        }
    }

    @Test
    @DisplayName("門口與出貨設定的紀錄都不能修改或刪除")
    void keepsRecords() {
        createDockDoor("DOOR-1");
        assertThat(status(put(warehouse, SETTINGS, settings(false, "測試")))).isEqualTo(200);

        for (String table : List.of("outbound_dock_door_records", "outbound_facility_settings_records")) {
            assertThatThrownBy(() -> jdbcTemplate.update("UPDATE " + table + " SET reason = '改掉'"))
                    .hasMessageContaining("only accepts new rows");
            assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM " + table))
                    .hasMessageContaining("only accepts new rows");
        }
    }

    private String createDockDoor(String code) {
        ResponseEntity<String> created = post(warehouse, DOORS, body(code, code));
        assertThat(status(created)).isEqualTo(200);
        return field(created, "dockDoorId");
    }

    private UUID otherFacility() {
        UUID facilityId = IdGenerator.nextId();
        jdbcTemplate.update(
                "INSERT INTO facilities (id, code, name) VALUES (?, ?, '另一座倉庫')", facilityId, "WH-" + facilityId);
        return facilityId;
    }

    private String body(String code, String name) {
        return jsonMapper.writeValueAsString(Map.of("code", code, "name", name));
    }

    private String updateBody(String code, String name, boolean disabled, String reason) {
        Map<String, Object> dockDoor = new LinkedHashMap<>();
        dockDoor.put("code", code);
        dockDoor.put("name", name);
        dockDoor.put("disabled", disabled);
        dockDoor.put("reason", reason);
        return jsonMapper.writeValueAsString(dockDoor);
    }

    private String settings(boolean stagingRequired, String reason) {
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("stagingRequired", stagingRequired);
        settings.put("reason", reason);
        return jsonMapper.writeValueAsString(settings);
    }

    private String load(String loadId, String deliveryMethod, String dockDoorId) {
        return jsonMapper.writeValueAsString(Map.of(
                "loadId",
                loadId,
                "deliveryMethod",
                deliveryMethod,
                "dockDoorId",
                dockDoorId,
                "plannedDepartureAt",
                "2099-01-01T10:00:00Z"));
    }

    private String loadChange(String dockDoorId, String reason) {
        Map<String, Object> change = new LinkedHashMap<>();
        change.put("dockDoorId", dockDoorId);
        change.put("plannedDepartureAt", "2099-01-01T10:00:00Z");
        change.put("reason", reason);
        return jsonMapper.writeValueAsString(change);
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

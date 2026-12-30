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
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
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

/** 從 HTTP 登入開始，驗證庫存更正的規則、權限、紀錄，以及同時操作時數量不會多也不會少。 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
@DisplayName("庫存更正 API")
class StockCorrectionApiIntegrationTest {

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
        ownerStaffA = logIn("owner-a", Role.OWNER_STAFF, Set.of(OrderFixtures.OWNER_ID));
        support = logIn("support", Role.SYSTEM_SUPPORT, Set.of());
        save(stock, OrderFixtures.OWNER_ID, OrderFixtures.LOCATION_ID, EXPIRY, 100);
    }

    @AfterEach
    void clearDatabase() {
        SitDatabase.clear(jdbcTemplate);
    }

    @Test
    @DisplayName("更正數量：多或少都留下一筆紀錄，寫明誰、改前、改後與原因；相同編號重送只更正一次")
    void correctsQuantity() {
        UUID first = IdGenerator.nextId();
        assertThat(status(correctQuantity(first, 100, 97, "重新點數"))).isEqualTo(200);
        assertThat(status(correctQuantity(first, 100, 97, "重新點數"))).isEqualTo(200);
        assertThat(onHand(stock)).isEqualTo(97);
        assertThat(availabilityEvents()).isZero();

        assertThat(status(correctQuantity(IdGenerator.nextId(), 97, 120, "找到一箱漏點的")))
                .isEqualTo(200);
        assertThat(onHand(stock)).isEqualTo(120);
        assertThat(availabilityEvents()).isOne();

        JsonNode stockRecords = stockRecords(warehouse);
        assertThat(stockRecords.size()).isEqualTo(2);
        JsonNode latest = stockRecords.get(0);
        assertThat(latest.get("type").asString()).isEqualTo("QUANTITY_CORRECTED");
        assertThat(latest.get("reason").asString()).isEqualTo("找到一箱漏點的");
        assertThat(latest.get("userId").asString()).isEqualTo(userId("warehouse"));
        assertThat(latest.get("changes").get(0).get("onHandBefore").asInt()).isEqualTo(97);
        assertThat(latest.get("changes").get(0).get("onHandAfter").asInt()).isEqualTo(120);
        assertThat(stockRecords.get(1).get("referenceId").asString()).isEqualTo(first.toString());

        assertThat(jdbcTemplate.queryForObject(
                        "SELECT demand_quantity FROM stock_moves WHERE correction_id = ? AND to_location_id = ?",
                        Integer.class,
                        first,
                        ADJUSTMENT_LOCATION_ID))
                .isEqualTo(3);
        assertConsistent();
    }

    @Test
    @DisplayName("已保留給訂單的數量不能更正，剩下的可以")
    void keepsReservedStock() {
        Instant allocatedAt = PostgreSQLTestConfiguration.NOW.minusSeconds(1);
        MovementFixtures.seedAssignedPicking(
                jdbcTemplate,
                OrderFixtures.allocatedOrder(
                        IdGenerator.nextId(), "SKU-1", 30, allocatedAt.minusSeconds(1), allocatedAt),
                stock,
                30);

        for (ResponseEntity<String> rejected : List.of(
                correctQuantity(IdGenerator.nextId(), 100, 29, "重新點數"),
                correctLocation(IdGenerator.nextId(), 71, SECOND_LOCATION_ID),
                correctExpiry(IdGenerator.nextId(), 71, OTHER_EXPIRY))) {
            assertThat(status(rejected)).isEqualTo(422);
            assertThat(field(rejected, "code")).isEqualTo("INVENTORY_STOCK_RESERVED");
        }
        assertThat(count("stock_records")).isZero();

        assertThat(status(correctLocation(IdGenerator.nextId(), 70, SECOND_LOCATION_ID)))
                .isEqualTo(200);
        assertThat(onHand(stock)).isEqualTo(30);
        assertThat(totalOnHand()).isEqualTo(100);
        assertConsistent();
    }

    @Test
    @DisplayName("數量已答應給訂單、還沒指定儲位時，更正後不能少於已答應的數量")
    void keepsQuantityPromisedWithoutLocation() {
        MovementFixtures.seedReservedPicking(
                jdbcTemplate,
                OrderFixtures.pendingOrder(
                        IdGenerator.nextId(), "SKU-1", 10, PostgreSQLTestConfiguration.NOW.minusSeconds(1)));

        for (ResponseEntity<String> rejected : List.of(
                correctQuantity(IdGenerator.nextId(), 100, 9, "重新點數"),
                correctExpiry(IdGenerator.nextId(), 91, LocalDate.of(2020, 1, 1)))) {
            assertThat(status(rejected)).isEqualTo(422);
            assertThat(field(rejected, "code")).isEqualTo("INVENTORY_STOCK_RESERVED");
        }
        assertThat(count("stock_records")).isZero();

        // 換儲位不會讓倉庫變少，所以全部都能更正。
        assertThat(status(correctLocation(IdGenerator.nextId(), 100, SECOND_LOCATION_ID)))
                .isEqualTo(200);
        assertThat(totalOnHand()).isEqualTo(100);
        assertConsistent();
    }

    @Test
    @DisplayName("沒有效期的商品可以更正儲位並併成一批，但沒有效期可以更正")
    void correctsStockWithoutExpiryDate() {
        jdbcTemplate.update("DELETE FROM stock_quants");
        jdbcTemplate.update("UPDATE products SET has_expiry_date = FALSE");
        save(stock, OrderFixtures.OWNER_ID, OrderFixtures.LOCATION_ID, null, 100);

        assertThat(status(correctLocation(IdGenerator.nextId(), 40, SECOND_LOCATION_ID)))
                .isEqualTo(200);
        assertThat(status(correctLocation(IdGenerator.nextId(), 10, SECOND_LOCATION_ID)))
                .isEqualTo(200);
        assertThat(count("stock_quants")).isEqualTo(2);
        assertThat(onHand(stock)).isEqualTo(50);
        assertThat(status(correctExpiry(IdGenerator.nextId(), 10, EXPIRY))).isEqualTo(400);
        assertConsistent();
    }

    @Test
    @DisplayName("更正儲位：只搬指定的數量，總數不變；那裡已有同一批貨就併在一起")
    void correctsLocation() {
        assertThat(status(correctLocation(IdGenerator.nextId(), 40, SECOND_LOCATION_ID)))
                .isEqualTo(200);
        ResponseEntity<String> second = correctLocation(IdGenerator.nextId(), 10, SECOND_LOCATION_ID);

        JsonNode changes = json(second).get("changes");
        assertThat(changes.get(0).get("locationId").asString()).isEqualTo(OrderFixtures.LOCATION_ID.toString());
        assertThat(changes.get(0).get("onHandBefore").asInt()).isEqualTo(60);
        assertThat(changes.get(0).get("onHandAfter").asInt()).isEqualTo(50);
        assertThat(changes.get(1).get("locationId").asString()).isEqualTo(SECOND_LOCATION_ID.toString());
        assertThat(changes.get(1).get("onHandBefore").asInt()).isEqualTo(40);
        assertThat(changes.get(1).get("onHandAfter").asInt()).isEqualTo(50);
        assertThat(changes.get(1).get("inDate").asString()).isEqualTo(IN_DATE.toString());
        assertThat(count("stock_quants")).isEqualTo(2);
        assertThat(totalOnHand()).isEqualTo(100);
        assertThat(availabilityEvents()).isEqualTo(2);
        assertConsistent();
    }

    @Test
    @DisplayName("只能更正到同一座倉庫裡、存在而且不同的儲位")
    void rejectsInvalidLocations() {
        ResponseEntity<String> otherFacility =
                correctLocation(IdGenerator.nextId(), 1, OrderFixtures.OTHER_LOCATION_ID);
        assertThat(status(otherFacility)).isEqualTo(422);
        assertThat(field(otherFacility, "code")).isEqualTo("INVENTORY_STOCK_LOCATION_IN_ANOTHER_FACILITY");
        assertThat(status(correctLocation(IdGenerator.nextId(), 1, IdGenerator.nextId())))
                .isEqualTo(404);
        assertThat(status(correctLocation(IdGenerator.nextId(), 1, ADJUSTMENT_LOCATION_ID)))
                .isEqualTo(404);
        assertThat(status(correctLocation(IdGenerator.nextId(), 1, OrderFixtures.LOCATION_ID)))
                .isEqualTo(400);
        assertThat(onHand(stock)).isEqualTo(100);
    }

    @Test
    @DisplayName("更正效期：可以只改一部分；原本已過期的改成未過期後，才通知等貨的訂單")
    void correctsExpiry() {
        assertThat(status(correctExpiry(IdGenerator.nextId(), 25, OTHER_EXPIRY)))
                .isEqualTo(200);
        assertThat(onHand(stock)).isEqualTo(75);
        assertThat(totalOnHand()).isEqualTo(100);
        assertThat(availabilityEvents()).isZero();

        UUID expired = IdGenerator.nextId();
        save(expired, OrderFixtures.OWNER_ID, SECOND_LOCATION_ID, LocalDate.of(2020, 1, 1), 5);
        assertThat(status(post(warehouse, "/stock-quants/" + expired + "/expiry-correction", """
                        {"correctionId": "%s", "quantity": 5, "actualExpiryDate": "%s", "reason": "年份打錯"}
                        """.formatted(
                                IdGenerator.nextId(), EXPIRY))))
                .isEqualTo(200);
        assertThat(onHand(expired)).isZero();
        assertThat(availabilityEvents()).isOne();
        assertConsistent();
    }

    @Test
    @DisplayName("數量已經改變、內容不同卻用相同編號、沒有原因：都不更正")
    void rejectsOutdatedOrAmbiguousRequests() {
        UUID correction = IdGenerator.nextId();
        assertThat(status(correctQuantity(correction, 100, 90, "重新點數"))).isEqualTo(200);

        ResponseEntity<String> outdated = correctQuantity(IdGenerator.nextId(), 100, 95, "重新點數");
        assertThat(status(outdated)).isEqualTo(409);
        assertThat(field(outdated, "code")).isEqualTo("INVENTORY_STOCK_CHANGED");
        for (ResponseEntity<String> different : List.of(
                correctQuantity(correction, 100, 80, "重新點數"),
                correctQuantity(correction, 100, 90, "別的原因"),
                correctLocation(correction, 10, SECOND_LOCATION_ID))) {
            assertThat(status(different)).isEqualTo(409);
            assertThat(field(different, "code")).isEqualTo("INVENTORY_STOCK_CORRECTION_CONFLICT");
        }
        assertThat(status(correctQuantity(IdGenerator.nextId(), 90, 80, " "))).isEqualTo(400);
        assertThat(onHand(stock)).isEqualTo(90);
        assertThat(count("stock_records")).isOne();
    }

    @Test
    @DisplayName("只有倉庫人員能更正；貨主人員只看得到自己貨主的紀錄")
    void limitsAccess() {
        UUID foreign = IdGenerator.nextId();
        save(foreign, OrderFixtures.OTHER_OWNER_ID, OrderFixtures.LOCATION_ID, EXPIRY, 10);
        for (String kind : List.of("quantity", "location", "expiry")) {
            String path = "/stock-quants/" + stock + "/" + kind + "-correction";
            assertThat(status(post(ownerStaffA, path, "{}"))).as(path).isEqualTo(403);
            assertThat(status(post(support, path, "{}"))).as(path).isEqualTo(403);
            assertThat(status(post(null, path, "{}"))).as(path).isEqualTo(401);
        }
        correctQuantity(IdGenerator.nextId(), 100, 99, "重新點數");
        assertThat(status(post(warehouse, "/stock-quants/" + foreign + "/quantity-correction", """
                        {"correctionId": "%s", "expectedOnHandQuantity": 10, "actualOnHandQuantity": 9, "reason": "破損"}
                        """.formatted(
                                IdGenerator.nextId()))))
                .isEqualTo(200);

        assertThat(stockRecords(warehouse).size()).isEqualTo(2);
        assertThat(stockRecords(support).size()).isEqualTo(2);
        assertThat(stockRecords(ownerStaffA).size()).isOne();
        assertThat(status(get(ownerStaffA, recordsPath() + "&ownerId=" + OrderFixtures.OTHER_OWNER_ID)))
                .isEqualTo(403);
        assertThat(status(get(null, recordsPath()))).isEqualTo(401);
    }

    @Test
    @DisplayName("兩個人同時更正同一批貨：總數不變，每次成功都有紀錄，沒成功的回 409 或 422")
    void keepsTheTotalWhenCorrectedConcurrently() throws Exception {
        int requests = 8;
        CountDownLatch start = new CountDownLatch(1);
        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(requests)) {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                results.add(executor.submit(() -> {
                    start.await();
                    return status(correctLocation(IdGenerator.nextId(), 30, SECOND_LOCATION_ID));
                }));
            }
            start.countDown();
            for (Future<Integer> result : results) {
                statuses.add(result.get());
            }
        }

        assertThat(statuses).isSubsetOf(200, 409, 422).contains(200);
        int succeeded = (int) statuses.stream().filter(status -> status == 200).count();
        assertThat(onHand(stock)).isEqualTo(100 - 30 * succeeded);
        assertThat(totalOnHand()).isEqualTo(100);
        assertThat(count("stock_records")).isEqualTo(succeeded);
        assertConsistent();
    }

    @Test
    @DisplayName("紀錄不能修改或刪除")
    void keepsRecordsUnchanged() {
        correctQuantity(IdGenerator.nextId(), 100, 99, "重新點數");

        for (String statement : List.of(
                "UPDATE stock_records SET reason = '別的原因'",
                "DELETE FROM stock_record_changes",
                "UPDATE stock_record_changes SET on_hand_after = 1")) {
            assertThatThrownBy(() -> jdbcTemplate.update(statement)).hasMessageContaining("only accepts new rows");
        }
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

    private ResponseEntity<String> correctQuantity(UUID correctionId, int expected, int actual, String reason) {
        return post(warehouse, "/stock-quants/" + stock + "/quantity-correction", """
                {"correctionId": "%s", "expectedOnHandQuantity": %d, "actualOnHandQuantity": %d, "reason": "%s"}
                """.formatted(
                        correctionId, expected, actual, reason));
    }

    private ResponseEntity<String> correctLocation(UUID correctionId, int quantity, UUID locationId) {
        return post(warehouse, "/stock-quants/" + stock + "/location-correction", """
                {"correctionId": "%s", "quantity": %d, "actualLocationId": "%s", "reason": "放錯儲位"}
                """.formatted(
                        correctionId, quantity, locationId));
    }

    private ResponseEntity<String> correctExpiry(UUID correctionId, int quantity, LocalDate expiryDate) {
        return post(warehouse, "/stock-quants/" + stock + "/expiry-correction", """
                {"correctionId": "%s", "quantity": %d, "actualExpiryDate": "%s", "reason": "效期看錯"}
                """.formatted(
                        correctionId, quantity, expiryDate));
    }

    private static String recordsPath() {
        return "/stock-records?facilityId=" + OrderFixtures.FACILITY_ID;
    }

    private JsonNode stockRecords(String accessToken) {
        ResponseEntity<String> response = get(accessToken, recordsPath());
        assertThat(status(response)).isEqualTo(200);
        return json(response);
    }

    private int onHand(UUID stockQuantId) {
        return stockQuantStore.findById(stockQuantId).orElseThrow().getOnHandQuantity();
    }

    private int totalOnHand() {
        return jdbcTemplate.queryForObject("SELECT SUM(on_hand_quantity) FROM stock_quants", Integer.class);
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

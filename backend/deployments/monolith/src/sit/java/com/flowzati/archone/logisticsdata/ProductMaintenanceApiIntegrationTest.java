package com.flowzati.archone.logisticsdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.identity.application.store.UserStore;
import com.flowzati.archone.identity.domain.aggregate.User;
import com.flowzati.archone.identity.domain.enums.Role;
import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.testsupport.OrderFixtures;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import com.flowzati.archone.testsupport.SitDatabase;
import java.time.LocalDate;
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
import org.springframework.dao.DataIntegrityViolationException;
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

/** 從 HTTP 登入開始，驗證新增與修改商品的規則、權限與紀錄。 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
@DisplayName("商品建檔 API")
class ProductMaintenanceApiIntegrationTest {

    private static final String PASSWORD = "password";
    private static final String PRODUCTS = "/owners/" + OrderFixtures.OWNER_ID + "/products";
    private static final String NEW_CUP = """
            {"productCode": "P-CUP", "name": "馬克杯", "temperatureZone": "AMBIENT", "hasExpiryDate": false,
             "skus": [{"skuCode": "CUP-RED", "specName": "紅色", "weightGram": 350},
                      {"skuCode": "CUP-BLUE", "specName": "藍色", "weightGram": 355}]}
            """;

    @LocalServerPort
    private int port;

    @Autowired
    private UserStore userStore;

    @Autowired
    private StockQuantStore stockQuantStore;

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
        OrderFixtures.seedCatalog(jdbcTemplate, OrderFixtures.OTHER_OWNER_ID, "SKU-1");
        warehouse = logIn("warehouse", Role.WAREHOUSE_STAFF, Set.of());
        ownerStaffA = logIn("owner-a", Role.OWNER_STAFF, Set.of(OrderFixtures.OWNER_ID));
    }

    @AfterEach
    void clearDatabase() {
        SitDatabase.clear(jdbcTemplate);
    }

    @Test
    @DisplayName("新增商品與規格後查得到；紀錄寫明誰新增了什麼")
    void createsProductWithSkus() {
        ResponseEntity<String> created = post(ownerStaffA, PRODUCTS, NEW_CUP);
        assertThat(status(created)).isEqualTo(200);
        assertThat(json(created).get("hasExpiryDate").asBoolean()).isFalse();

        assertThat(json(get(warehouse, PRODUCTS + "/P-CUP/skus")))
                .extracting(sku -> sku.get("skuCode").asString())
                .containsExactly("CUP-BLUE", "CUP-RED");

        JsonNode records = records();
        assertThat(records)
                .extracting(entry -> entry.get("type").asString())
                .containsExactly("SKU_ADDED", "SKU_ADDED", "PRODUCT_CREATED");
        assertThat(records)
                .allSatisfy(entry -> assertThat(entry.get("userId").asString()).isEqualTo(userId("owner-a")));
        assertThat(records.get(2).get("changes"))
                .extracting(change -> change.get("after").asString())
                .containsExactly("馬克杯", "AMBIENT", "false");
    }

    @Test
    @DisplayName("代碼重複、代碼格式不對、沒有規格、重量不是正數：都不新增")
    void rejectsInvalidProducts() {
        post(warehouse, PRODUCTS, NEW_CUP);

        ResponseEntity<String> sameProduct = post(warehouse, PRODUCTS, NEW_CUP);
        assertThat(status(sameProduct)).isEqualTo(409);
        assertThat(field(sameProduct, "code")).isEqualTo("CATALOG_PRODUCT_CODE_EXISTS");

        ResponseEntity<String> sameSku = post(warehouse, PRODUCTS, NEW_CUP.replace("P-CUP", "P-OTHER"));
        assertThat(status(sameSku)).isEqualTo(409);
        assertThat(field(sameSku, "code")).isEqualTo("CATALOG_SKU_CODE_EXISTS");
        assertThat(status(get(warehouse, PRODUCTS + "/P-OTHER/records"))).isEqualTo(404);

        String another = NEW_CUP.replace("P-CUP", "P-NEW").replace("CUP-", "NEW-");
        assertThat(status(post(warehouse, PRODUCTS, another.replace("P-NEW", "P/NEW"))))
                .isEqualTo(400);
        assertThat(status(post(warehouse, PRODUCTS, another.replace("350", "0"))))
                .isEqualTo(400);
        assertThat(status(post(warehouse, PRODUCTS, another.replace("NEW-BLUE", "NEW-RED"))))
                .isEqualTo(400);
        assertThat(status(post(warehouse, PRODUCTS, """
                        {"productCode": "P-NEW", "name": "空的", "temperatureZone": "AMBIENT",
                         "hasExpiryDate": true, "skus": []}
                        """))).isEqualTo(400);
        assertThat(count("product_records")).isEqualTo(3);
    }

    @Test
    @DisplayName("修改必須填原因，紀錄只列出真的改變的內容；沒有改變就不留紀錄")
    void updatesProductAndSku() {
        post(warehouse, PRODUCTS, NEW_CUP);

        assertThat(status(updateCup("馬克杯", false, " "))).isEqualTo(400);
        assertThat(status(updateCup("馬克杯", false, "確認"))).isEqualTo(200);
        assertThat(count("product_records")).isEqualTo(3);

        assertThat(status(updateCup("陶瓷馬克杯", false, "補上材質"))).isEqualTo(200);
        assertThat(status(put(
                        warehouse,
                        PRODUCTS + "/P-CUP/skus/CUP-RED",
                        "{\"specName\": \"紅色\", \"weightGram\": 360, \"reason\": \"重新秤重\"}")))
                .isEqualTo(200);
        assertThat(status(post(
                        warehouse,
                        PRODUCTS + "/P-CUP/skus",
                        "{\"skuCode\": \"CUP-GREEN\", \"specName\": \"綠色\", \"weightGram\": 350}")))
                .isEqualTo(200);

        JsonNode records = records();
        assertThat(records.size()).isEqualTo(6);
        assertThat(records.get(0).get("skuCode").asString()).isEqualTo("CUP-GREEN");
        JsonNode weight = records.get(1);
        assertThat(weight.get("reason").asString()).isEqualTo("重新秤重");
        assertThat(weight.get("changes").size()).isOne();
        assertThat(weight.get("changes").get(0).get("before").asString()).isEqualTo("350");
        assertThat(weight.get("changes").get(0).get("after").asString()).isEqualTo("360");
        JsonNode name = records.get(2);
        assertThat(name.get("changes").size()).isOne();
        assertThat(name.get("changes").get(0).get("before").asString()).isEqualTo("馬克杯");

        assertThat(status(put(
                        warehouse,
                        PRODUCTS + "/P-CUP/skus/SKU-1",
                        "{\"specName\": \"別款的規格\", \"weightGram\": 1, \"reason\": \"測試\"}")))
                .isEqualTo(404);
    }

    @Test
    @DisplayName("規格可以加上、更換、清除條碼，都留紀錄；條碼不能跟同貨主另一個規格的條碼或編碼相同")
    void maintainsSkuBarcodes() {
        post(warehouse, PRODUCTS, NEW_CUP);

        assertThat(json(get(warehouse, PRODUCTS + "/P-CUP/skus"))
                        .get(0)
                        .get("barcode")
                        .isNull())
                .as("條碼可以不填")
                .isTrue();
        assertThat(field(putSku("CUP-RED", "\"4710001000017\"", "補上條碼"), "barcode"))
                .isEqualTo("4710001000017");
        assertThat(status(putSku("CUP-BLUE", "\"4710001000017\"", "補上條碼")))
                .as("另一個規格已經用了這個條碼")
                .isEqualTo(409);
        assertThat(status(putSku("CUP-BLUE", "\"CUP-RED\"", "補上條碼")))
                .as("條碼跟另一個規格的編碼相同，掃到時分不出是哪一個")
                .isEqualTo(409);
        assertThat(status(post(
                        warehouse,
                        PRODUCTS + "/P-CUP/skus",
                        "{\"skuCode\": \"4710001000017\", \"specName\": \"綠色\", \"weightGram\": 350}")))
                .as("新規格的編碼跟既有的條碼相同")
                .isEqualTo(409);
        assertThat(status(putSku("CUP-BLUE", "\" 4710001000024\"", "補上條碼")))
                .as("條碼前後不能有空白")
                .isEqualTo(400);
        assertThat(status(putSku("CUP-RED", "\"CUP-RED\"", "條碼就是編碼")))
                .as("條碼可以跟自己的編碼相同")
                .isEqualTo(200);
        assertThat(json(putSku("CUP-RED", "null", "標籤撕掉了")).get("barcode").isNull())
                .as("送出沒有條碼就是清除")
                .isTrue();

        JsonNode cleared = records().get(0).get("changes").get(0);
        assertThat(cleared.get("field").asString()).isEqualTo("BARCODE");
        assertThat(cleared.get("before").asString()).isEqualTo("CUP-RED");
        assertThat(cleared.get("after").isNull()).isTrue();
        JsonNode added = records().get(2).get("changes").get(0);
        assertThat(added.get("before").isNull()).isTrue();
        assertThat(added.get("after").asString()).isEqualTo("4710001000017");

        assertThat(status(post(
                        warehouse,
                        PRODUCTS + "/P-CUP/skus",
                        "{\"skuCode\": \"CUP-GREEN\", \"specName\": \"綠色\", \"weightGram\": 350,"
                                + " \"barcode\": \"4710001000031\"}")))
                .isEqualTo(200);
        assertThat(records().get(0).get("changes"))
                .as("新增規格時，條碼也記在新增的內容裡")
                .anyMatch(change -> change.get("field").asString().equals("BARCODE")
                        && change.get("after").asString().equals("4710001000031"));
    }

    @Test
    @DisplayName("還沒上架前可以改是否有效期，有過庫存就不行；庫存的效期必須符合商品設定")
    void locksExpirySettingOnceStocked() {
        post(warehouse, PRODUCTS, NEW_CUP);
        assertThat(status(updateCup("馬克杯", true, "選錯"))).isEqualTo(200);
        assertThat(status(updateCup("馬克杯", false, "還是沒有效期"))).isEqualTo(200);

        assertThatThrownBy(() -> stock(LocalDate.of(2027, 8, 1))).isInstanceOf(DataIntegrityViolationException.class);
        stock(null);
        assertThatThrownBy(() -> stock(null)).isInstanceOf(DataIntegrityViolationException.class);

        ResponseEntity<String> rejected = updateCup("馬克杯", true, "選錯");
        assertThat(status(rejected)).isEqualTo(422);
        assertThat(field(rejected, "code")).isEqualTo("CATALOG_EXPIRY_SETTING_IN_USE");
        assertThat(status(updateCup("陶瓷馬克杯", false, "補上材質"))).isEqualTo(200);
    }

    @Test
    @DisplayName("貨主人員只能維護自己的商品；系統維運人員只能查看；沒有登入不能用")
    void restrictsAccess() {
        String otherOwner =
                PRODUCTS.replace(OrderFixtures.OWNER_ID.toString(), OrderFixtures.OTHER_OWNER_ID.toString());
        String support = logIn("support", Role.SYSTEM_SUPPORT, Set.of());

        assertThat(status(post(ownerStaffA, otherOwner, NEW_CUP))).isEqualTo(403);
        assertThat(status(post(support, PRODUCTS, NEW_CUP))).isEqualTo(403);
        assertThat(status(post(null, PRODUCTS, NEW_CUP))).isEqualTo(401);
        post(warehouse, PRODUCTS, NEW_CUP);
        assertThat(status(put(support, PRODUCTS + "/P-CUP", "{}"))).isEqualTo(403);
        assertThat(status(get(support, PRODUCTS + "/P-CUP/records"))).isEqualTo(200);
        assertThat(status(get(ownerStaffA, otherOwner + "/P-CUP/records"))).isEqualTo(403);
    }

    @Test
    @DisplayName("紀錄不能修改或刪除")
    void keepsRecords() {
        post(warehouse, PRODUCTS, NEW_CUP);

        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE product_records SET reason = '改掉'"))
                .hasMessageContaining("only accepts new rows");
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM product_record_changes"))
                .hasMessageContaining("only accepts new rows");
    }

    private void stock(LocalDate expiryDate) {
        stockQuantStore.save(new StockQuant(
                IdGenerator.nextId(),
                OrderFixtures.OWNER_ID,
                OrderFixtures.LOCATION_ID,
                "CUP-RED",
                LocalDate.of(2026, 8, 1),
                expiryDate,
                10,
                0,
                null));
    }

    private ResponseEntity<String> updateCup(String name, boolean hasExpiryDate, String reason) {
        return put(warehouse, PRODUCTS + "/P-CUP", """
                {"name": "%s", "temperatureZone": "AMBIENT", "hasExpiryDate": %s, "reason": "%s"}
                """.formatted(name, hasExpiryDate, reason));
    }

    private ResponseEntity<String> putSku(String skuCode, String barcodeJson, String reason) {
        String specName = skuCode.equals("CUP-RED") ? "紅色" : "藍色";
        int weightGram = skuCode.equals("CUP-RED") ? 350 : 355;
        return put(warehouse, PRODUCTS + "/P-CUP/skus/" + skuCode, """
                {"specName": "%s", "weightGram": %d, "barcode": %s, "reason": "%s"}
                """.formatted(
                        specName, weightGram, barcodeJson, reason));
    }

    private JsonNode records() {
        ResponseEntity<String> response = get(warehouse, PRODUCTS + "/P-CUP/records");
        assertThat(status(response)).isEqualTo(200);
        return json(response);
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

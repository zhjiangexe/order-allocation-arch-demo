package com.flowzati.archone.bootstrap.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.identity.application.store.UserStore;
import com.flowzati.archone.identity.domain.aggregate.User;
import com.flowzati.archone.identity.domain.enums.Role;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import com.flowzati.archone.testsupport.SitDatabase;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
@DisplayName("登入與通行證")
class LoginIntegrationTest {

    private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000901");
    private static final String USERNAME = "warehouse";
    private static final String PASSWORD = "correct horse battery staple";

    @LocalServerPort
    private int port;

    @Autowired
    private UserStore userStore;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void createUser() {
        saveUser(true);
    }

    @AfterEach
    void clearDatabase() {
        SitDatabase.clear(jdbcTemplate);
    }

    @Test
    @DisplayName("正確帳密可取得 8 小時有效的通行證，並能用它呼叫業務 API")
    void logsInAndCallsBusinessApi() {
        ResponseEntity<String> login = login(USERNAME, PASSWORD);

        assertThat(login.getStatusCode().value()).isEqualTo(200);
        assertThat(Instant.parse(json(login).get("expiresAt").asString()))
                .isEqualTo(PostgreSQLTestConfiguration.NOW.plus(Duration.ofHours(8)));
        assertThat(get("/orders", accessToken(login)).getStatusCode().value()).isEqualTo(200);
    }

    @Test
    @DisplayName("查詢目前使用者應回傳身分與角色，不含密碼雜湊")
    void returnsCurrentUser() {
        ResponseEntity<String> response = get("/auth/me", accessToken(login(USERNAME, PASSWORD)));

        assertThat(jsonMapper.readValue(response.getBody(), Map.class))
                .isEqualTo(Map.of("userId", USER_ID.toString(), "displayName", "倉庫人員", "role", "WAREHOUSE_STAFF"));
    }

    @Test
    @DisplayName("用編號查姓名只回傳編號與姓名，查不到的不回傳")
    void returnsUserNames() {
        ResponseEntity<String> response = get(
                "/user-names?userId=" + USER_ID + "&userId=" + new UUID(0, 99), accessToken(login(USERNAME, PASSWORD)));

        assertThat(jsonMapper.readValue(response.getBody(), List.class))
                .containsExactly(Map.of("userId", USER_ID.toString(), "displayName", "倉庫人員"));
    }

    @Test
    @DisplayName("密碼只存雜湊值")
    void storesOnlyPasswordHash() {
        assertThat(jdbcTemplate.queryForObject("SELECT password_hash FROM users", String.class))
                .startsWith("{bcrypt}")
                .doesNotContain(PASSWORD);
    }

    @Test
    @DisplayName("帳號不存在、密碼錯誤與已停用的回應完全相同")
    void doesNotRevealWhyLoginFailed() {
        ResponseEntity<String> wrongPassword = login(USERNAME, "wrong");
        ResponseEntity<String> unknownUser = login("nobody", PASSWORD);
        saveUser(false);
        ResponseEntity<String> disabledUser = login(USERNAME, PASSWORD);

        assertThat(wrongPassword.getStatusCode().value()).isEqualTo(401);
        assertThat(json(wrongPassword).get("code").asString()).isEqualTo("LOGIN_FAILED");
        assertThat(unknownUser.getStatusCode()).isEqualTo(wrongPassword.getStatusCode());
        assertThat(unknownUser.getBody()).isEqualTo(wrongPassword.getBody());
        assertThat(disabledUser.getStatusCode()).isEqualTo(wrongPassword.getStatusCode());
        assertThat(disabledUser.getBody()).isEqualTo(wrongPassword.getBody());
    }

    @Test
    @DisplayName("沒填帳號或密碼應回 400")
    void rejectsBlankCredentials() {
        assertThat(login("", PASSWORD).getStatusCode().value()).isEqualTo(400);
        assertThat(login(USERNAME, "").getStatusCode().value()).isEqualTo(400);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/auth/me",
                "/user-names",
                "/orders",
                "/stock-operations",
                "/owners",
                "/internal/ordering/orders/00000000-0000-0000-0000-000000000001",
                "/path-that-does-not-exist"
            })
    @DisplayName("沒帶通行證一律 401，包含不存在的路徑")
    void requiresAccessToken(String path) {
        ResponseEntity<String> response = get(path, null);

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        assertThat(response.getHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE)).startsWith("Bearer");
    }

    @Test
    @DisplayName("寫入型 API 沒帶通行證也應回 401")
    void requiresAccessTokenForWrites() {
        assertThat(post("/orders", "{}").getStatusCode().value()).isEqualTo(401);
        assertThat(post("/stock-receipts", "{}").getStatusCode().value()).isEqualTo(401);
    }

    @Test
    @DisplayName("模組之間的查詢，登入後仍不可由外部呼叫")
    void rejectsInternalApi() {
        ResponseEntity<String> response = get(
                "/internal/ordering/orders/00000000-0000-0000-0000-000000000001",
                accessToken(login(USERNAME, PASSWORD)));

        assertThat(response.getStatusCode().value()).isEqualTo(403);
    }

    @Test
    @DisplayName("健康檢查不需登入")
    void keepsHealthPublic() {
        assertThat(get("/actuator/health", null).getStatusCode().value()).isNotEqualTo(401);
    }

    @Test
    @DisplayName("帳號停用後，已發出的通行證立即失效")
    void rejectsTokenOfDisabledUser() {
        String accessToken = accessToken(login(USERNAME, PASSWORD));
        saveUser(false);

        assertThat(get("/orders", accessToken).getStatusCode().value()).isEqualTo(401);
    }

    @Test
    @DisplayName("通行證過期、簽章金鑰不同、簽發者不同、被竄改或使用者不存在時應回 401")
    void rejectsInvalidTokens() {
        Instant now = PostgreSQLTestConfiguration.NOW;
        JwtEncoder otherKey = NimbusJwtEncoder.withSecretKey(new SecretKeySpec(
                        "another-signing-key-that-is-long-enough".getBytes(StandardCharsets.UTF_8), "HmacSHA256"))
                .algorithm(MacAlgorithm.HS256)
                .build();
        String valid = token(jwtEncoder, "archone", USER_ID.toString(), now.plusSeconds(60));

        assertThat(statusOf(valid)).as("對照組").isEqualTo(200);
        assertThat(statusOf(token(jwtEncoder, "archone", USER_ID.toString(), now.minus(Duration.ofHours(1)))))
                .as("過期")
                .isEqualTo(401);
        assertThat(statusOf(token(otherKey, "archone", USER_ID.toString(), now.plusSeconds(60))))
                .as("簽章金鑰不同")
                .isEqualTo(401);
        assertThat(statusOf(token(jwtEncoder, "someone-else", USER_ID.toString(), now.plusSeconds(60))))
                .as("簽發者不同")
                .isEqualTo(401);
        assertThat(statusOf(token(jwtEncoder, "archone", "not-a-user-id", now.plusSeconds(60))))
                .as("使用者 ID 格式錯誤")
                .isEqualTo(401);
        assertThat(statusOf(token(jwtEncoder, "archone", "00000000-0000-0000-0000-000000000999", now.plusSeconds(60))))
                .as("使用者不存在")
                .isEqualTo(401);
        assertThat(statusOf("not.a.token")).as("不是通行證").isEqualTo(401);
    }

    @Test
    @DisplayName("帳號不可重複")
    void rejectsDuplicateUsername() {
        assertThatThrownBy(() -> userStore.save(new User(
                        UUID.fromString("00000000-0000-0000-0000-000000000902"),
                        USERNAME,
                        "另一人",
                        "hash",
                        Role.OWNER_STAFF,
                        true,
                        Set.of())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void saveUser(boolean enabled) {
        userStore.save(new User(
                USER_ID, USERNAME, "倉庫人員", passwordEncoder.encode(PASSWORD), Role.WAREHOUSE_STAFF, enabled, Set.of()));
    }

    private static String token(JwtEncoder encoder, String issuer, String subject, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(subject)
                .issuedAt(expiresAt.minusSeconds(60))
                .expiresAt(expiresAt)
                .build();
        return encoder.encode(JwtEncoderParameters.from(
                        JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private int statusOf(String accessToken) {
        return get("/orders", accessToken).getStatusCode().value();
    }

    private ResponseEntity<String> login(String username, String password) {
        return post("/auth/login", jsonMapper.writeValueAsString(Map.of("username", username, "password", password)));
    }

    private ResponseEntity<String> get(String path, String accessToken) {
        RestClient.RequestHeadersSpec<?> request = client().get().uri(path);
        if (accessToken != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        return request.retrieve().toEntity(String.class);
    }

    private ResponseEntity<String> post(String path, String body) {
        return client().post()
                .uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toEntity(String.class);
    }

    private RestClient client() {
        return RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(status -> true, (request, response) -> {})
                .build();
    }

    private JsonNode json(ResponseEntity<String> response) {
        return jsonMapper.readTree(response.getBody());
    }

    private String accessToken(ResponseEntity<String> login) {
        return json(login).get("accessToken").asString();
    }
}

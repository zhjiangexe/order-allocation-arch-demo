package com.flowzati.archone.bootstrap.security.passwordlogin;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param signingKey 簽章金鑰，至少 32 bytes；沒有設定或太短時應用程式不啟動
 * @param issuer 簽發者，驗證時必須相同
 * @param timeToLive 有效期限
 */
@ConfigurationProperties("archone.security.access-token")
public record AccessTokenProperties(String signingKey, String issuer, Duration timeToLive) {

    /** HS256 要求金鑰長度不得小於雜湊長度（RFC 7518 §3.2）。 */
    private static final int MIN_SIGNING_KEY_BYTES = 32;

    public AccessTokenProperties {
        if (signingKey == null || signingKey.getBytes(StandardCharsets.UTF_8).length < MIN_SIGNING_KEY_BYTES) {
            throw new IllegalArgumentException(
                    "Access token signing key must be at least " + MIN_SIGNING_KEY_BYTES + " bytes");
        }
    }

    SecretKey secretKey() {
        return new SecretKeySpec(signingKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    /** Record 預設的 toString 會把金鑰印進 log。 */
    @Override
    public String toString() {
        return "AccessTokenProperties[issuer=" + issuer + ", timeToLive=" + timeToLive + "]";
    }
}

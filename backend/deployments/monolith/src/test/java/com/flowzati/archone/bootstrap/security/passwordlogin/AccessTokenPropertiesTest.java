package com.flowzati.archone.bootstrap.security.passwordlogin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("通行證設定")
class AccessTokenPropertiesTest {

    private static final String SIGNING_KEY = "0123456789abcdef0123456789abcdef";

    @ParameterizedTest(name = "[{index}] signingKey={0}")
    @NullAndEmptySource
    @ValueSource(strings = {"0123456789abcdef0123456789abcde"})
    @DisplayName("沒有設定金鑰或短於 32 bytes 時應拒絕，讓應用程式無法啟動")
    void rejectsMissingOrShortSigningKey(String signingKey) {
        assertThatThrownBy(() -> new AccessTokenProperties(signingKey, "archone", Duration.ofHours(8)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("signing key");
    }

    @Test
    @DisplayName("印出設定與登入請求時不應包含機密")
    void hidesSecretsFromToString() {
        assertThat(new AccessTokenProperties(SIGNING_KEY, "archone", Duration.ofHours(8)))
                .asString()
                .doesNotContain(SIGNING_KEY);
        assertThat(new LoginRequest("amy", "my-password")).asString().doesNotContain("my-password");
    }
}

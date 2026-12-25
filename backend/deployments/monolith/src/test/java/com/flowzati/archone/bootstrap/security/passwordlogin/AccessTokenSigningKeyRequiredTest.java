package com.flowzati.archone.bootstrap.security.passwordlogin;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** 讀取真正的 application.properties，確認未設定金鑰時不會用某個看得到的文字當金鑰。 */
@DisplayName("簽章金鑰必須由環境提供")
class AccessTokenSigningKeyRequiredTest {

    private static final String ENVIRONMENT_VARIABLE = "ORDER_PROMISING_ACCESS_TOKEN_SIGNING_KEY";

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(PropertiesConfiguration.class);

    @Test
    @DisplayName("沒有設定時應無法啟動")
    void failsToStartWithoutSigningKey() {
        contextRunner.run(context ->
                assertThat(context).getFailure().rootCause().hasMessageContaining("signing key must be at least"));
    }

    @Test
    @DisplayName("有設定時應使用環境提供的值")
    void usesSigningKeyFromEnvironment() {
        String signingKey = "0123456789abcdef0123456789abcdef";

        contextRunner
                .withSystemProperties(ENVIRONMENT_VARIABLE + "=" + signingKey)
                .run(context -> assertThat(
                                context.getBean(AccessTokenProperties.class).signingKey())
                        .isEqualTo(signingKey));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AccessTokenProperties.class)
    static class PropertiesConfiguration {}
}

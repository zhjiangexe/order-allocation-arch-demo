package com.flowzati.archone.inventory.movement.infrastructure.configuration;

import com.flowzati.archone.inventory.movement.domain.policy.RecountConfirmationPolicy;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(StockRecountProperties.class)
public class StockRecountConfiguration {

    @Bean
    RecountConfirmationPolicy recountConfirmationPolicy(StockRecountProperties properties) {
        return new RecountConfirmationPolicy(
                properties.differenceLimit(), properties.rollingLimit(), properties.rollingPeriod());
    }
}

package com.flowzati.archone.architecture.fixture.violation.componentbean.infrastructure.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

/** 在 @Component 裡宣告 @Bean（lite mode）：@Bean 只能在 @Configuration。 */
@Component
public class ShipmentClockProvider {
    @Bean
    String shipmentZone() {
        return "UTC";
    }
}

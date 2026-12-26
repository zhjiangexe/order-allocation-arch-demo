package com.flowzati.archone.support.spring.orchestration;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class OrchestrationModeAnnotationsTest {

    private static final String MODE = "archone.fulfillment.orchestration-mode=";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(EventsOnly.class, SwitchableEventsOnly.class, TemporalOnly.class, BothModes.class);

    @Test
    @DisplayName("沒有設定模式時使用 Events")
    void defaultsToEvents() {
        runner.run(context -> assertThat(context)
                .hasSingleBean(EventsOnly.class)
                .hasSingleBean(SwitchableEventsOnly.class)
                .hasSingleBean(BothModes.class)
                .hasBean("eventsBean")
                .doesNotHaveBean(TemporalOnly.class)
                .doesNotHaveBean("temporalBean"));
    }

    @Test
    @DisplayName("Events 模式只啟用 Events 與未標註的類別")
    void enablesEventsOnly() {
        runner.withPropertyValues(MODE + "events")
                .run(context -> assertThat(context)
                        .hasSingleBean(EventsOnly.class)
                        .hasSingleBean(BothModes.class)
                        .hasBean("eventsBean")
                        .doesNotHaveBean(TemporalOnly.class)
                        .doesNotHaveBean("temporalBean"));
    }

    @Test
    @DisplayName("Temporal 模式只啟用 Temporal 與未標註的類別")
    void enablesTemporalOnly() {
        runner.withPropertyValues(MODE + "temporal")
                .run(context -> assertThat(context)
                        .hasSingleBean(TemporalOnly.class)
                        .hasSingleBean(BothModes.class)
                        .hasBean("temporalBean")
                        .doesNotHaveBean(EventsOnly.class)
                        .doesNotHaveBean(SwitchableEventsOnly.class)
                        .doesNotHaveBean("eventsBean"));
    }

    @Test
    @DisplayName("模式標記與其他設定條件必須同時成立")
    void combinesWithOtherConditions() {
        runner.withPropertyValues(MODE + "events", "test.switch=false")
                .run(context -> assertThat(context)
                        .hasSingleBean(EventsOnly.class)
                        .doesNotHaveBean(SwitchableEventsOnly.class));
    }

    @Configuration(proxyBeanMethods = false)
    @EnabledInEventsMode
    static class EventsOnly {}

    @Configuration(proxyBeanMethods = false)
    @EnabledInEventsMode
    @ConditionalOnProperty(name = "test.switch", havingValue = "true", matchIfMissing = true)
    static class SwitchableEventsOnly {}

    @Configuration(proxyBeanMethods = false)
    @EnabledInTemporalMode
    static class TemporalOnly {}

    @Configuration(proxyBeanMethods = false)
    static class BothModes {

        @Bean
        @EnabledInEventsMode
        String eventsBean() {
            return "events";
        }

        @Bean
        @EnabledInTemporalMode
        String temporalBean() {
            return "temporal";
        }
    }
}

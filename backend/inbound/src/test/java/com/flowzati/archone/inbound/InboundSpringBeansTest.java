package com.flowzati.archone.inbound;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.flowzati.archone.inbound.application.usecase.ConfirmArrivalUsecase;
import com.flowzati.archone.inbound.application.usecase.ConfirmPutawayUsecase;
import com.flowzati.archone.inbound.application.usecase.RecordInspectionUsecase;
import com.flowzati.archone.inbound.application.usecase.RegisterInboundOperationUsecase;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.repository.JpaInboundOperationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

class InboundSpringBeansTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(ScanInbound.class)
            .withBean(JpaInboundOperationRepository.class, () -> mock(JpaInboundOperationRepository.class));

    @Test
    void exposesEveryInboundUsecaseAsASpringBean() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(RegisterInboundOperationUsecase.class);
            assertThat(context).hasSingleBean(ConfirmArrivalUsecase.class);
            assertThat(context).hasSingleBean(RecordInspectionUsecase.class);
            assertThat(context).hasSingleBean(ConfirmPutawayUsecase.class);
        });
    }

    @Configuration(proxyBeanMethods = false)
    @ComponentScan("com.flowzati.archone.inbound")
    static class ScanInbound {}
}

package com.flowzati.archone.inbound.infrastructure.configuration;

import com.flowzati.archone.inbound.application.port.StockUpdateWorkflowPort;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.application.usecase.RequestStockUpdateUsecase;
import com.flowzati.archone.inbound.infrastructure.temporal.TemporalStockUpdateWorkflowAdapter;
import com.flowzati.archone.support.spring.orchestration.EnabledInTemporalMode;
import io.temporal.client.WorkflowClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Temporal 模式：上架後由 Temporal Workflow 增加庫存。 */
@Configuration(proxyBeanMethods = false)
@EnabledInTemporalMode
public class TemporalStockUpdateConfiguration {

    @Bean
    StockUpdateWorkflowPort stockUpdateWorkflowPort(WorkflowClient workflowClient) {
        return new TemporalStockUpdateWorkflowAdapter(workflowClient);
    }

    @Bean
    RequestStockUpdateUsecase requestStockUpdateUsecase(
            InboundOrderStore inboundOrderStore, StockUpdateWorkflowPort stockUpdateWorkflowPort) {
        return new RequestStockUpdateUsecase(inboundOrderStore, stockUpdateWorkflowPort);
    }
}

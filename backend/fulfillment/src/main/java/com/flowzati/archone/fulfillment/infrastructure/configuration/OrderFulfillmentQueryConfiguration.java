package com.flowzati.archone.fulfillment.infrastructure.configuration;

import com.flowzati.archone.fulfillment.application.enums.FulfillmentWorkflowQueryStatus;
import com.flowzati.archone.fulfillment.application.port.FulfillmentWorkflowStateReader;
import com.flowzati.archone.fulfillment.application.result.FulfillmentWorkflowQueryResult;
import com.flowzati.archone.fulfillment.application.usecase.GetOrderFulfillmentUsecase;
import com.flowzati.archone.fulfillment.infrastructure.temporal.TemporalFulfillmentWorkflowStateReader;
import com.flowzati.archone.inventory.api.operation.InventoryOperationQueryApi;
import com.flowzati.archone.ordering.api.query.OrderQueryApi;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentQueryApi;
import com.flowzati.archone.support.spring.orchestration.EnabledInEventsMode;
import com.flowzati.archone.support.spring.orchestration.EnabledInTemporalMode;
import io.temporal.client.WorkflowClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Assembles the DEMO query without exposing configuration loading to the service.
 */
@Configuration(proxyBeanMethods = false)
public class OrderFulfillmentQueryConfiguration {
    @Bean
    @EnabledInEventsMode
    FulfillmentWorkflowStateReader eventDrivenFulfillmentWorkflowStateReader() {
        return _ -> new FulfillmentWorkflowQueryResult(FulfillmentWorkflowQueryStatus.NOT_APPLICABLE, null);
    }

    @Bean
    @EnabledInTemporalMode
    FulfillmentWorkflowStateReader temporalFulfillmentWorkflowStateReader(WorkflowClient workflowClient) {
        return new TemporalFulfillmentWorkflowStateReader(workflowClient);
    }

    @Bean
    GetOrderFulfillmentUsecase orderFulfillmentQueryService(
            OrderQueryApi orders,
            InventoryOperationQueryApi operations,
            OutboundShipmentQueryApi shipments,
            FulfillmentWorkflowStateReader reader) {
        return new GetOrderFulfillmentUsecase(orders, operations, shipments, reader);
    }
}

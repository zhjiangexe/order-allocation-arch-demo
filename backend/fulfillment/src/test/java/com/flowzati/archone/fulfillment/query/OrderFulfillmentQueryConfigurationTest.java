package com.flowzati.archone.fulfillment.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.fulfillment.application.enums.FulfillmentWorkflowQueryStatus;
import com.flowzati.archone.fulfillment.application.usecase.GetOrderFulfillmentUsecase;
import com.flowzati.archone.fulfillment.infrastructure.configuration.OrderFulfillmentProperties;
import com.flowzati.archone.fulfillment.infrastructure.configuration.OrderFulfillmentQueryConfiguration;
import com.flowzati.archone.inventory.api.operation.InventoryOperationQueryApi;
import com.flowzati.archone.orchestration.contract.workflow.order.OrderFulfillmentWorkflow;
import com.flowzati.archone.ordering.api.query.OrderQueryApi;
import com.flowzati.archone.ordering.api.query.OrderQueryView;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentQueryApi;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class OrderFulfillmentQueryConfigurationTest {
    private final UUID orderId = IdGenerator.nextId();
    private final OrderQueryApi orders = mock(OrderQueryApi.class);
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TestPropertiesConfiguration.class, OrderFulfillmentQueryConfiguration.class)
            .withBean(OrderQueryApi.class, () -> orders)
            .withBean(InventoryOperationQueryApi.class, () -> mock(InventoryOperationQueryApi.class))
            .withBean(OutboundShipmentQueryApi.class, () -> mock(OutboundShipmentQueryApi.class));

    @Test
    void assemblesEventsByDefaultWithoutReader() {
        prepareOrder();
        runner.run(context -> {
            var response = context.getBean(GetOrderFulfillmentUsecase.class).query(orderId);
            assertThat(response.workflowQueryStatus()).isEqualTo(FulfillmentWorkflowQueryStatus.NOT_APPLICABLE);
        });
    }

    @Test
    void passesConfiguredTemporalModeToService() {
        prepareOrder();
        OrderFulfillmentWorkflow workflow = mock(OrderFulfillmentWorkflow.class);
        when(workflow.state()).thenThrow(mock(WorkflowNotFoundException.class));
        WorkflowClient workflowClient = mock(WorkflowClient.class);
        when(workflowClient.newWorkflowStub(
                        OrderFulfillmentWorkflow.class, OrderFulfillmentWorkflow.workflowId(orderId)))
                .thenReturn(workflow);
        runner.withPropertyValues("archone.fulfillment.orchestration-mode=temporal")
                .withBean(WorkflowClient.class, () -> workflowClient)
                .run(context -> {
                    var response =
                            context.getBean(GetOrderFulfillmentUsecase.class).query(orderId);
                    assertThat(response.workflowQueryStatus()).isEqualTo(FulfillmentWorkflowQueryStatus.NOT_FOUND);
                });
    }

    @Test
    void rejectsUnknownModeDuringAssembly() {
        runner.withPropertyValues("archone.fulfillment.orchestration-mode=typo")
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .isInstanceOf(IllegalArgumentException.class)
                        .hasMessageContaining("FulfillmentOrchestrationMode.Driver.typo"));
    }

    private void prepareOrder() {
        when(orders.get(orderId)).thenReturn(mock(OrderQueryView.class));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(OrderFulfillmentProperties.class)
    static class TestPropertiesConfiguration {}
}

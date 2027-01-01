package com.flowzati.archone.fulfillment.infrastructure.configuration;

import com.flowzati.archone.fulfillment.application.port.OrderFulfillmentWorkflowPort;
import com.flowzati.archone.fulfillment.application.usecase.RecordShipmentCancelledUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordShipmentHandedOverUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordShipmentReleasedUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordShipmentUnreleasedUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordStockReservationLostUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordStockReservedUsecase;
import com.flowzati.archone.fulfillment.application.usecase.StartOrderFulfillmentUsecase;
import com.flowzati.archone.fulfillment.infrastructure.temporal.TemporalOrderFulfillmentWorkflowAdapter;
import com.flowzati.archone.support.spring.orchestration.EnabledInTemporalMode;
import io.temporal.client.WorkflowClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Temporal 模式：訂單履約流程由 Temporal Workflow 管理。 */
@Configuration(proxyBeanMethods = false)
@EnabledInTemporalMode
public class TemporalOrderFulfillmentConfiguration {

    @Bean
    OrderFulfillmentWorkflowPort orderFulfillmentWorkflowPort(WorkflowClient workflowClient) {
        return new TemporalOrderFulfillmentWorkflowAdapter(workflowClient);
    }

    @Bean
    StartOrderFulfillmentUsecase startOrderFulfillmentUsecase(OrderFulfillmentWorkflowPort port) {
        return new StartOrderFulfillmentUsecase(port);
    }

    @Bean
    RecordStockReservedUsecase recordStockReservedUsecase(OrderFulfillmentWorkflowPort port) {
        return new RecordStockReservedUsecase(port);
    }

    @Bean
    RecordStockReservationLostUsecase recordStockReservationLostUsecase(OrderFulfillmentWorkflowPort port) {
        return new RecordStockReservationLostUsecase(port);
    }

    @Bean
    RecordShipmentReleasedUsecase recordShipmentReleasedUsecase(OrderFulfillmentWorkflowPort port) {
        return new RecordShipmentReleasedUsecase(port);
    }

    @Bean
    RecordShipmentUnreleasedUsecase recordShipmentUnreleasedUsecase(OrderFulfillmentWorkflowPort port) {
        return new RecordShipmentUnreleasedUsecase(port);
    }

    @Bean
    RecordShipmentHandedOverUsecase recordShipmentHandedOverUsecase(OrderFulfillmentWorkflowPort port) {
        return new RecordShipmentHandedOverUsecase(port);
    }

    @Bean
    RecordShipmentCancelledUsecase recordShipmentCancelledUsecase(OrderFulfillmentWorkflowPort port) {
        return new RecordShipmentCancelledUsecase(port);
    }
}

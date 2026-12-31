package com.flowzati.archone.outbound.process.entrypoint.messaging;

import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.OrderAllocationCommittedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservationLostIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlers;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import com.flowzati.archone.outbound.process.application.invocation.CreatePickingWorkCommand;
import com.flowzati.archone.outbound.process.application.usecase.CreatePickingWorkUsecase;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.HoldShipmentForStockCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.MovementLine;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.HoldShipmentForStockUsecase;
import com.flowzati.archone.outbound.shipment.entrypoint.messaging.OutboundEventSubscriptions;
import com.flowzati.archone.support.spring.orchestration.EnabledInEventsMode;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Events 模式：庫存保留後建立出貨單、儲位決定後建立揀貨工作、貨不夠時停止派工。
 *
 * <p>三種事件以訂單為 key 走同一個 topic，並由同一份訂閱處理，因此會依發生的順序到達。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
@EnabledInEventsMode
public class OutboundFulfillmentHandoffEventConsumer {

    private final CreateShipmentUsecase createShipmentUsecase;
    private final CreatePickingWorkUsecase createPickingWorkUsecase;
    private final HoldShipmentForStockUsecase holdShipmentForStockUsecase;

    public OutboundFulfillmentHandoffEventConsumer(
            CreateShipmentUsecase createShipmentUsecase,
            CreatePickingWorkUsecase createPickingWorkUsecase,
            HoldShipmentForStockUsecase holdShipmentForStockUsecase) {
        this.createShipmentUsecase = createShipmentUsecase;
        this.createPickingWorkUsecase = createPickingWorkUsecase;
        this.holdShipmentForStockUsecase = holdShipmentForStockUsecase;
    }

    @Bean
    IntegrationEventDispatcher outboundFulfillmentHandoffIntegrationEventDispatcher(
            IntegrationEventDispatcherFactory factory) {
        IntegrationEventHandlers handlers = IntegrationEventHandlersBuilder.forDestination(
                        InventoryEventDestinations.ALLOCATION_EVENTS)
                .onEvent(OrderStockReservedIntegrationEvent.class, envelope -> onStockReserved(envelope.event()))
                .onEvent(
                        OrderAllocationCommittedIntegrationEvent.class,
                        envelope -> onStockOperationAssigned(envelope.event()))
                .onEvent(
                        OrderStockReservationLostIntegrationEvent.class,
                        envelope -> onStockReservationLost(envelope.event()))
                .build();
        return factory.make(OutboundEventSubscriptions.FULFILLMENT_HANDOFF, handlers);
    }

    void onStockReserved(OrderStockReservedIntegrationEvent event) {
        createShipmentUsecase.handle(new CreateShipmentCommand(
                IdGenerator.nextId(),
                event.getStockOperationId(),
                event.getOrderId(),
                event.getOwnerId(),
                event.getFacilityId(),
                event.getMoves().stream()
                        .map(move ->
                                new MovementLine(move.orderLineId(), move.moveId(), move.skuCode(), move.quantity()))
                        .toList(),
                event.getDispatchBy(),
                event.getReleasePriority(),
                event.getReservedAt()));
    }

    void onStockOperationAssigned(OrderAllocationCommittedIntegrationEvent event) {
        createPickingWorkUsecase.execute(new CreatePickingWorkCommand(
                event.getStockOperationId(),
                event.getReleaseId(),
                event.picksByLocation().stream()
                        .map(pick -> new CreatePickingWorkCommand.Pick(
                                pick.orderLineId(),
                                pick.moveId(),
                                pick.skuCode(),
                                pick.locationId(),
                                pick.quantity(),
                                pick.expiryDate(),
                                pick.mixedExpiry()))
                        .toList()));
    }

    void onStockReservationLost(OrderStockReservationLostIntegrationEvent event) {
        holdShipmentForStockUsecase.execute(new HoldShipmentForStockCommand(event.getStockOperationId()));
    }
}

package com.flowzati.archone.inventory.movement.entrypoint.messaging;

import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.PutbackConfirmedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentCancelledIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.UnreturnedGoodsReportedIntegrationEvent;
import com.flowzati.archone.inventory.movement.application.invocation.CancelStockOperationCommand;
import com.flowzati.archone.inventory.movement.application.invocation.CancelStockOperationCommand.PickedGoods;
import com.flowzati.archone.inventory.movement.application.invocation.PutBackStockCommand;
import com.flowzati.archone.inventory.movement.application.invocation.RecountUnreturnedStockCommand;
import com.flowzati.archone.inventory.movement.application.usecase.CancelStockOperationUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.PutBackStockUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.RecountUnreturnedStockUsecase;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlers;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 兩種模式都一樣：倉庫停下取消的單、把已揀的貨放回儲位，或回報找不到、放不回去後，更新庫存。
 *
 * <p>這些事件同一張訂單在同一個分割區，放在同一個 subscriber 才會先取消，再處理取消後的貨。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
public class ShipmentCancellationEventConsumer {

    private final CancelStockOperationUsecase cancelStockOperationUsecase;
    private final PutBackStockUsecase putBackStockUsecase;
    private final RecountUnreturnedStockUsecase recountUnreturnedStockUsecase;

    public ShipmentCancellationEventConsumer(
            CancelStockOperationUsecase cancelStockOperationUsecase,
            PutBackStockUsecase putBackStockUsecase,
            RecountUnreturnedStockUsecase recountUnreturnedStockUsecase) {
        this.cancelStockOperationUsecase = cancelStockOperationUsecase;
        this.putBackStockUsecase = putBackStockUsecase;
        this.recountUnreturnedStockUsecase = recountUnreturnedStockUsecase;
    }

    @Bean
    IntegrationEventDispatcher inventoryShipmentCancellationIntegrationEventDispatcher(
            IntegrationEventDispatcherFactory factory) {
        IntegrationEventHandlers handlers = IntegrationEventHandlersBuilder.forDestination(
                        OutboundEventDestinations.SHIPMENT_EVENTS)
                .onEvent(ShipmentCancelledIntegrationEvent.class, envelope -> onShipmentCancelled(envelope.event()))
                .onEvent(PutbackConfirmedIntegrationEvent.class, envelope -> onPutbackConfirmed(envelope.event()))
                .onEvent(
                        UnreturnedGoodsReportedIntegrationEvent.class,
                        envelope -> onUnreturnedGoodsReported(envelope.event()))
                .build();
        return factory.make(MovementEventSubscriptions.SHIPMENT_CANCELLATIONS, handlers);
    }

    void onShipmentCancelled(ShipmentCancelledIntegrationEvent event) {
        cancelStockOperationUsecase.execute(new CancelStockOperationCommand(
                event.getStockOperationId(),
                event.getPickedGoods().stream()
                        .map(goods -> new PickedGoods(
                                goods.pickTaskId(),
                                goods.stockMoveId(),
                                goods.sourceLocationId(),
                                goods.expiryDate(),
                                goods.quantity()))
                        .toList(),
                event.getCancelledAt()));
    }

    void onUnreturnedGoodsReported(UnreturnedGoodsReportedIntegrationEvent event) {
        recountUnreturnedStockUsecase.execute(new RecountUnreturnedStockCommand(
                event.getReportId(),
                event.getPickTaskId(),
                event.getQuantity(),
                event.getReason(),
                event.getReportedAt(),
                event.getReportedBy()));
    }

    void onPutbackConfirmed(PutbackConfirmedIntegrationEvent event) {
        putBackStockUsecase.execute(new PutBackStockCommand(
                event.getPutbackId(),
                event.getPickTaskId(),
                event.getLocationId(),
                event.getQuantity(),
                event.getPutBackAt(),
                event.getPutBackBy()));
    }
}

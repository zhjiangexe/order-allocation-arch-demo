package com.flowzati.archone.inventory.movement.infrastructure.messaging;

import com.flowzati.archone.contracts.inventory.v1.InventoryAggregateTypes;
import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.StockOperationLifecycleIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.movement.application.enums.StockOperationLifecycleAction;
import com.flowzati.archone.inventory.movement.application.event.StockOperationCompleted;
import com.flowzati.archone.inventory.movement.application.event.StockOperationLifecycleChanged;
import com.flowzati.archone.inventory.movement.application.event.StockOperationLifecycleSnapshot;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublication;
import com.flowzati.archone.messaging.events.PublicationTarget;

/** Translates a source-neutral Inventory lifecycle fact to the durable stock-operation audit stream. */
public final class StockOperationLifecycleTranslator {

    private StockOperationLifecycleTranslator() {}

    public static IntegrationEventPublication translate(StockOperationLifecycleChanged lifecycleChanged) {
        return translate(lifecycleChanged.action(), lifecycleChanged.snapshot());
    }

    public static IntegrationEventPublication translate(StockOperationCompleted completed) {
        return translate(StockOperationLifecycleAction.COMPLETED, completed.snapshot());
    }

    private static IntegrationEventPublication translate(
            StockOperationLifecycleAction action, StockOperationLifecycleSnapshot snapshot) {
        var source = snapshot.source();
        var event = new StockOperationLifecycleIntegrationEvent(
                IdGenerator.nextId(),
                snapshot.stockOperationId(),
                snapshot.stockOperationTypeId(),
                source.sourceType().name(),
                source.sourceId(),
                source.allocationUnitKey(),
                contractAction(action),
                snapshot.moves().stream()
                        .map(move -> new StockOperationLifecycleIntegrationEvent.MoveSnapshot(
                                move.moveId(),
                                move.sourceLineId(),
                                move.skuCode(),
                                move.quantity(),
                                move.moveLines().stream()
                                        .map(line -> new StockOperationLifecycleIntegrationEvent.BatchSnapshot(
                                                line.stockQuantId(), line.quantity()))
                                        .toList()))
                        .toList(),
                snapshot.occurredAt());
        return new IntegrationEventPublication(
                event,
                new AggregateReference(
                        InventoryAggregateTypes.STOCK_OPERATION,
                        snapshot.stockOperationId().toString()),
                new PublicationTarget(
                        InventoryEventDestinations.STOCK_OPERATION_EVENTS,
                        snapshot.stockOperationId().toString()),
                snapshot.occurredAt());
    }

    /**
     * 合約上的值不跟著改名：這是已發布的 v1 內容，主題裡保留的舊訊息寫的是 {@code RELEASED}，改了會讓同一件事有兩種寫法。
     */
    private static StockOperationLifecycleIntegrationEvent.LifecycleAction contractAction(
            StockOperationLifecycleAction action) {
        return switch (action) {
            case UNRESERVED -> StockOperationLifecycleIntegrationEvent.LifecycleAction.RELEASED;
            case CANCELLED -> StockOperationLifecycleIntegrationEvent.LifecycleAction.CANCELLED;
            case COMPLETED -> StockOperationLifecycleIntegrationEvent.LifecycleAction.COMPLETED;
        };
    }
}

package com.flowzati.archone.outbound.shipment.application.event;

import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.valueobject.PickedGoods;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Application event stating that Outbound completed a Shipment cancellation.
 *
 * @param pickedGoods 已經從儲位拿走、還沒放回的貨
 */
public record ShipmentCancelled(
        UUID shipmentId,
        UUID stockOperationId,
        UUID orderId,
        UUID cancellationRequestId,
        Instant cancellationRequestedAt,
        String cancellationReason,
        Instant cancelledAt,
        List<PickedGoods> pickedGoods) {

    public ShipmentCancelled {
        Objects.requireNonNull(shipmentId, "Cancelled shipment ID is required");
        Objects.requireNonNull(stockOperationId, "Cancelled shipment stock operation ID is required");
        Objects.requireNonNull(orderId, "Cancelled shipment order ID is required");
        Objects.requireNonNull(cancellationRequestId, "Shipment cancellation request ID is required");
        Objects.requireNonNull(cancellationRequestedAt, "Shipment cancellation request time is required");
        Objects.requireNonNull(cancelledAt, "Shipment cancellation completion time is required");
        if (cancellationReason == null || cancellationReason.isBlank()) {
            throw new IllegalArgumentException("Shipment cancellation reason is required");
        }
        pickedGoods = List.copyOf(pickedGoods);
    }

    public static ShipmentCancelled from(Shipment shipment, List<PickedGoods> pickedGoods) {
        Objects.requireNonNull(shipment, "Cancelled shipment is required");
        return new ShipmentCancelled(
                shipment.id(),
                shipment.stockOperationId(),
                shipment.orderId(),
                shipment.cancellationRequestId(),
                shipment.cancellationRequestedAt(),
                shipment.cancellationReason(),
                shipment.cancelledAt(),
                pickedGoods);
    }
}

package com.flowzati.archone.outbound.api.shipment;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Public read model for shipments belonging to an order.
 *
 * @param load 排在哪班車上；還沒排，或訂單取消了，為 {@code null}
 */
public record OutboundShipmentView(
        UUID shipmentId,
        UUID stockOperationId,
        UUID orderId,
        UUID ownerId,
        UUID facilityId,
        String status,
        UUID waveId,
        Instant createdAt,
        Instant dispatchBy,
        int releasePriority,
        UUID cancellationRequestId,
        Instant cancellationRequestedAt,
        String cancellationReason,
        Instant cancelledAt,
        String cancellationState,
        List<OutboundShipmentLineView> lines,
        List<OutboundPickTaskView> pickTasks,
        List<OutboundCartonView> cartons,
        OutboundShipmentLoadView load) {

    public OutboundShipmentView {
        lines = List.copyOf(lines);
        pickTasks = List.copyOf(pickTasks);
        cartons = List.copyOf(cartons);
    }
}

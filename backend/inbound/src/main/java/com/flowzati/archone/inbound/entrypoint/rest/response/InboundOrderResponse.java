package com.flowzati.archone.inbound.entrypoint.rest.response;

import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.enums.InboundOrderStatus;
import com.flowzati.archone.inbound.domain.enums.ReceivingClosureType;
import com.flowzati.archone.inbound.domain.valueobject.ReceivingClosure;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record InboundOrderResponse(
        UUID inboundOrderId,
        UUID ownerId,
        UUID facilityId,
        String externalOrderNo,
        LocalDate expectedArrivalDate,
        String note,
        InboundOrderStatus status,
        boolean overdue,
        ActionResponse created,
        ActionResponse cancelled,
        ReceivingClosureResponse receivingClosed,
        List<Line> lines,
        List<ArrivalResponse> arrivals) {

    /** 每個商品的累計進度；尚欠與超出只看良品。 */
    public record Line(
            String skuCode,
            int expectedQuantity,
            int acceptedQuantity,
            int damagedQuantity,
            int putawayQuantity,
            int outstandingQuantity,
            int excessQuantity) {}

    public record ReceivingClosureResponse(ReceivingClosureType type, String reason, Instant at, UUID userId) {

        static ReceivingClosureResponse from(ReceivingClosure closure) {
            return closure == null
                    ? null
                    : new ReceivingClosureResponse(
                            closure.type(),
                            closure.reason(),
                            closure.stamp().at(),
                            closure.stamp().userId());
        }
    }

    public static InboundOrderResponse from(InboundOrder order, LocalDate today) {
        return new InboundOrderResponse(
                order.id(),
                order.ownerId(),
                order.facilityId(),
                order.externalOrderNo(),
                order.expectedArrivalDate(),
                order.note(),
                order.status(),
                order.isOverdue(today),
                ActionResponse.from(order.created()),
                ActionResponse.from(order.cancellation()),
                ReceivingClosureResponse.from(order.receivingClosure()),
                order.progress().stream()
                        .map(sku -> new Line(
                                sku.skuCode(),
                                sku.expectedQuantity(),
                                sku.acceptedQuantity(),
                                sku.damagedQuantity(),
                                sku.putawayQuantity(),
                                sku.outstandingQuantity(),
                                sku.excessQuantity()))
                        .toList(),
                order.arrivals().stream().map(ArrivalResponse::from).toList());
    }
}

package com.flowzati.archone.inbound.infrastructure.persistence.jpa.mapper;

import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.entity.AcceptedQuantityAdjustment;
import com.flowzati.archone.inbound.domain.entity.Arrival;
import com.flowzati.archone.inbound.domain.entity.Putaway;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import com.flowzati.archone.inbound.domain.valueobject.ArrivalLine;
import com.flowzati.archone.inbound.domain.valueobject.InboundOrderLine;
import com.flowzati.archone.inbound.domain.valueobject.InboundOrderRecord;
import com.flowzati.archone.inbound.domain.valueobject.ReasonedAction;
import com.flowzati.archone.inbound.domain.valueobject.ReceivingClosure;
import com.flowzati.archone.inbound.domain.valueobject.RecordedChange;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.model.ArrivalEntity;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.model.ArrivalLineEntity;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.model.ArrivalLinePrimaryKey;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.model.InboundOrderEntity;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.model.InboundOrderLineEntity;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.model.InboundOrderLinePrimaryKey;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.model.InboundOrderRecordChangeEntity;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.model.InboundOrderRecordEntity;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.model.PutawayEntity;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.model.QuantityAdjustmentEntity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

public final class InboundOrderMapper {

    private InboundOrderMapper() {}

    public static InboundOrderEntity toEntity(InboundOrder order) {
        ReasonedAction cancellation = order.cancellation();
        ReceivingClosure closure = order.receivingClosure();
        return new InboundOrderEntity(
                order.id(),
                order.ownerId(),
                order.facilityId(),
                order.externalOrderNo(),
                order.expectedArrivalDate(),
                order.status(),
                order.note(),
                order.created().at(),
                order.created().userId(),
                cancellation == null ? null : cancellation.stamp().at(),
                cancellation == null ? null : cancellation.stamp().userId(),
                cancellation == null ? null : cancellation.reason(),
                closure == null ? null : closure.stamp().at(),
                closure == null ? null : closure.stamp().userId(),
                closure == null ? null : closure.type(),
                closure == null ? null : closure.reason(),
                orderLines(order),
                order.arrivals().stream()
                        .map(arrival -> toEntity(arrival, order.facilityId()))
                        .toList());
    }

    public static InboundOrderRecordEntity toEntity(UUID inboundOrderId, InboundOrderRecord record) {
        return new InboundOrderRecordEntity(
                inboundOrderId,
                record.type(),
                record.arrivalId(),
                record.putawayId(),
                record.reason(),
                record.stamp().at(),
                record.stamp().userId(),
                record.changes().stream()
                        .map(change -> new InboundOrderRecordChangeEntity(
                                change.field(), change.skuCode(), change.before(), change.after()))
                        .toList());
    }

    public static InboundOrderRecord toDomain(InboundOrderRecordEntity entity) {
        return new InboundOrderRecord(
                entity.getType(),
                entity.getArrivalId(),
                entity.getPutawayId(),
                entity.getChanges().stream()
                        .map(change -> new RecordedChange(
                                change.getField(),
                                change.getSkuCode(),
                                change.getValueBefore(),
                                change.getValueAfter()))
                        .toList(),
                entity.getReason(),
                new ActionStamp(entity.getRecordedAt(), entity.getRecordedBy()));
    }

    private static List<InboundOrderLineEntity> orderLines(InboundOrder order) {
        List<InboundOrderLine> lines = order.lines();
        return IntStream.range(0, lines.size())
                .mapToObj(index -> new InboundOrderLineEntity(
                        new InboundOrderLinePrimaryKey(order.id(), index + 1),
                        order.ownerId(),
                        lines.get(index).skuCode(),
                        lines.get(index).expectedQuantity()))
                .toList();
    }

    private static ArrivalEntity toEntity(Arrival arrival, UUID facilityId) {
        ReasonedAction closure = arrival.putawayClosure();
        List<ArrivalLine> lines = arrival.lines();
        return new ArrivalEntity(
                arrival.id(),
                arrival.sequence(),
                arrival.status(),
                arrival.arrived().at(),
                arrival.arrived().userId(),
                at(arrival.withdrawn()),
                userId(arrival.withdrawn()),
                at(arrival.inspected()),
                userId(arrival.inspected()),
                closure == null ? null : closure.stamp().at(),
                closure == null ? null : closure.stamp().userId(),
                closure == null ? null : closure.reason(),
                IntStream.range(0, lines.size())
                        .mapToObj(index -> new ArrivalLineEntity(
                                new ArrivalLinePrimaryKey(arrival.id(), index + 1),
                                lines.get(index).skuCode(),
                                lines.get(index).acceptedQuantity(),
                                lines.get(index).damagedQuantity()))
                        .toList(),
                arrival.putaways().stream()
                        .map(putaway -> new PutawayEntity(
                                putaway.id(),
                                putaway.skuCode(),
                                facilityId,
                                putaway.locationId(),
                                putaway.inDate(),
                                putaway.expiryDate(),
                                putaway.quantity(),
                                putaway.status(),
                                putaway.putAway().at(),
                                putaway.putAway().userId(),
                                putaway.stockUpdateStartedAt()))
                        .toList(),
                arrival.adjustments().stream()
                        .map(adjustment -> new QuantityAdjustmentEntity(
                                adjustment.id(),
                                adjustment.skuCode(),
                                adjustment.quantityBefore(),
                                adjustment.quantityAfter(),
                                adjustment.action().reason(),
                                adjustment.action().stamp().at(),
                                adjustment.action().stamp().userId()))
                        .toList());
    }

    public static InboundOrder toDomain(InboundOrderEntity entity) {
        return InboundOrder.rehydrate(
                entity.getId(),
                entity.getOwnerId(),
                entity.getFacilityId(),
                entity.getExternalOrderNo(),
                entity.getExpectedArrivalDate(),
                entity.getLines().stream()
                        .map(line -> new InboundOrderLine(line.getSkuCode(), line.getExpectedQuantity()))
                        .toList(),
                new ActionStamp(entity.getCreatedAt(), entity.getCreatedBy()),
                entity.getNote(),
                reasonedAction(entity.getCancellationReason(), entity.getCancelledAt(), entity.getCancelledBy()),
                entity.getReceivingClosureType() == null
                        ? null
                        : new ReceivingClosure(
                                entity.getReceivingClosureType(),
                                entity.getReceivingClosureReason(),
                                new ActionStamp(entity.getReceivingClosedAt(), entity.getReceivingClosedBy())),
                entity.getArrivals().stream().map(InboundOrderMapper::toDomain).toList());
    }

    private static Arrival toDomain(ArrivalEntity entity) {
        return Arrival.rehydrate(
                entity.getId(),
                entity.getSequence(),
                new ActionStamp(entity.getArrivedAt(), entity.getArrivedBy()),
                stamp(entity.getWithdrawnAt(), entity.getWithdrawnBy()),
                stamp(entity.getInspectedAt(), entity.getInspectedBy()),
                entity.getLines().stream()
                        .map(line -> new ArrivalLine(
                                line.getSkuCode(), line.getAcceptedQuantity(), line.getDamagedQuantity()))
                        .toList(),
                entity.getPutaways().stream()
                        .map(putaway -> new Putaway(
                                putaway.getId(),
                                putaway.getSkuCode(),
                                putaway.getLocationId(),
                                putaway.getInDate(),
                                putaway.getExpiryDate(),
                                putaway.getQuantity(),
                                putaway.getStatus(),
                                new ActionStamp(putaway.getPutAwayAt(), putaway.getPutAwayBy()),
                                putaway.getStockUpdateStartedAt()))
                        .toList(),
                entity.getAdjustments().stream()
                        .map(adjustment -> new AcceptedQuantityAdjustment(
                                adjustment.getId(),
                                adjustment.getSkuCode(),
                                adjustment.getQuantityBefore(),
                                adjustment.getQuantityAfter(),
                                reasonedAction(
                                        adjustment.getReason(),
                                        adjustment.getAdjustedAt(),
                                        adjustment.getAdjustedBy())))
                        .toList(),
                reasonedAction(
                        entity.getPutawayClosureReason(), entity.getPutawayClosedAt(), entity.getPutawayClosedBy()));
    }

    private static ActionStamp stamp(Instant at, UUID userId) {
        return at == null ? null : new ActionStamp(at, userId);
    }

    private static ReasonedAction reasonedAction(String reason, Instant at, UUID userId) {
        return at == null ? null : new ReasonedAction(reason, new ActionStamp(at, userId));
    }

    private static Instant at(ActionStamp stamp) {
        return stamp == null ? null : stamp.at();
    }

    private static UUID userId(ActionStamp stamp) {
        return stamp == null ? null : stamp.userId();
    }
}

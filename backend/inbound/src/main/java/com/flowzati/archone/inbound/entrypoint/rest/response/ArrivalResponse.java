package com.flowzati.archone.inbound.entrypoint.rest.response;

import com.flowzati.archone.inbound.domain.entity.Arrival;
import com.flowzati.archone.inbound.domain.enums.ArrivalStatus;
import com.flowzati.archone.inbound.domain.enums.PutawayStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ArrivalResponse(
        UUID arrivalId,
        int sequence,
        ArrivalStatus status,
        ActionResponse arrived,
        ActionResponse withdrawn,
        ActionResponse inspected,
        ActionResponse putawayClosed,
        List<Line> lines,
        List<Putaway> putaways,
        List<Adjustment> quantityAdjustments) {

    public record Line(String skuCode, int acceptedQuantity, int damagedQuantity, int putawayQuantity) {}

    public record Putaway(
            UUID putawayId,
            String skuCode,
            UUID locationId,
            LocalDate inDate,
            LocalDate expiryDate,
            int quantity,
            PutawayStatus status,
            ActionResponse putAway) {}

    public record Adjustment(String skuCode, int quantityBefore, int quantityAfter, ActionResponse adjusted) {}

    static ArrivalResponse from(Arrival arrival) {
        return new ArrivalResponse(
                arrival.id(),
                arrival.sequence(),
                arrival.status(),
                ActionResponse.from(arrival.arrived()),
                ActionResponse.from(arrival.withdrawn()),
                ActionResponse.from(arrival.inspected()),
                ActionResponse.from(arrival.putawayClosure()),
                arrival.lines().stream()
                        .map(line -> new Line(
                                line.skuCode(),
                                line.acceptedQuantity(),
                                line.damagedQuantity(),
                                arrival.putawayQuantity(line.skuCode())))
                        .toList(),
                arrival.putaways().stream()
                        .map(putaway -> new Putaway(
                                putaway.id(),
                                putaway.skuCode(),
                                putaway.locationId(),
                                putaway.inDate(),
                                putaway.expiryDate(),
                                putaway.quantity(),
                                putaway.status(),
                                ActionResponse.from(putaway.putAway())))
                        .toList(),
                arrival.adjustments().stream()
                        .map(adjustment -> new Adjustment(
                                adjustment.skuCode(),
                                adjustment.quantityBefore(),
                                adjustment.quantityAfter(),
                                ActionResponse.from(adjustment.action())))
                        .toList());
    }
}

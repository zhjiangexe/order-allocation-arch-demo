package com.flowzati.archone.outbound.shipment.infrastructure.persistence.jpa.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipTo;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentLine;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShipmentMapperTest {

    private static final Instant CREATED_AT = Instant.parse("2026-08-20T01:00:00Z");

    @Test
    void roundTripsTheCompleteShipmentAggregateGraph() {
        UUID shipmentId = id(1);
        UUID waveId = id(2);
        ShipmentLine line = new ShipmentLine(id(3), id(4), "SKU-A", 3, null);
        Shipment shipment = Shipment.create(
                shipmentId,
                id(6),
                id(7),
                "SO-1",
                DeliveryMethod.OWN_FLEET,
                null,
                new ShipTo("100", "台北市測試路 1 號"),
                id(8),
                id(9),
                List.of(line),
                CREATED_AT.plusSeconds(3_600),
                80,
                CREATED_AT);
        shipment.expedite(CREATED_AT.plusSeconds(1));
        shipment.release(waveId, false, CREATED_AT.plusSeconds(2));
        shipment.recordPickingStarted(CREATED_AT.plusSeconds(3));
        shipment.cancel(id(12), CREATED_AT.plusSeconds(4), "customer request", CREATED_AT.plusSeconds(5));
        shipment.completeCancellation(CREATED_AT.plusSeconds(6));

        Shipment restored = ShipmentMapper.toDomain(ShipmentMapper.toEntity(shipment));

        assertThat(restored).usingRecursiveComparison().isEqualTo(shipment);
    }

    private static UUID id(long value) {
        return new UUID(0, value);
    }
}

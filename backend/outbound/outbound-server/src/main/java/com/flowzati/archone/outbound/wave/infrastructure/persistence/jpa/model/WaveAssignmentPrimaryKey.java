package com.flowzati.archone.outbound.wave.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** 波次＋出貨單。出貨單因貨不夠離開後可以排進另一個波次，因此同一張出貨單可能有多筆。 */
@Embeddable
public class WaveAssignmentPrimaryKey implements Serializable {

    @Column(name = "wave_id", nullable = false)
    private UUID waveId;

    @Column(name = "shipment_id", nullable = false)
    private UUID shipmentId;

    protected WaveAssignmentPrimaryKey() {}

    public WaveAssignmentPrimaryKey(UUID waveId, UUID shipmentId) {
        this.waveId = waveId;
        this.shipmentId = shipmentId;
    }

    public UUID getShipmentId() {
        return shipmentId;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof WaveAssignmentPrimaryKey that
                && Objects.equals(waveId, that.waveId)
                && Objects.equals(shipmentId, that.shipmentId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(waveId, shipmentId);
    }
}

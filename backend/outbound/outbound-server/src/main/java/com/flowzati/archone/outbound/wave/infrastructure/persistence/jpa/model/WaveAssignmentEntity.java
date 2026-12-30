package com.flowzati.archone.outbound.wave.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbound_wave_assignments")
public class WaveAssignmentEntity {

    @EmbeddedId
    private WaveAssignmentPrimaryKey id;

    @Column(name = "line_count", nullable = false)
    private int lineCount;

    @Column(name = "unit_count", nullable = false)
    private int unitCount;

    @Column(name = "release_priority", nullable = false)
    private int releasePriority;

    @Column(name = "dispatch_by", nullable = false)
    private Instant dispatchBy;

    protected WaveAssignmentEntity() {}

    public WaveAssignmentEntity(
            UUID waveId, UUID shipmentId, int lineCount, int unitCount, int releasePriority, Instant dispatchBy) {
        this.id = new WaveAssignmentPrimaryKey(waveId, shipmentId);
        this.lineCount = lineCount;
        this.unitCount = unitCount;
        this.releasePriority = releasePriority;
        this.dispatchBy = dispatchBy;
    }

    public UUID getShipmentId() {
        return id.getShipmentId();
    }

    public int getLineCount() {
        return lineCount;
    }

    public int getUnitCount() {
        return unitCount;
    }

    public int getReleasePriority() {
        return releasePriority;
    }

    public Instant getDispatchBy() {
        return dispatchBy;
    }
}

package com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.model;

import com.flowzati.archone.outbound.packing.domain.enums.PackingWorkStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "outbound_packing_works")
public class PackingWorkEntity {

    @Id
    private UUID id;

    @Column(name = "shipment_id", nullable = false, unique = true)
    private UUID shipmentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PackingWorkStatus status;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "started_by")
    private UUID startedBy;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "completed_by")
    private UUID completedBy;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "work_id", insertable = false, updatable = false)
    @OrderBy("id.skuCode ASC")
    private List<PackingLineEntity> lines = new ArrayList<>();

    @Version
    @Column(nullable = false)
    private Long version;

    protected PackingWorkEntity() {}

    public PackingWorkEntity(
            UUID id, UUID shipmentId, List<PackingLineEntity> lines, Instant startedAt, UUID startedBy) {
        this.id = Objects.requireNonNull(id, "PackingWork ID is required");
        this.shipmentId = shipmentId;
        this.lines.addAll(lines);
        this.startedAt = startedAt;
        this.startedBy = startedBy;
    }

    public UUID getId() {
        return id;
    }

    public UUID getShipmentId() {
        return shipmentId;
    }

    public PackingWorkStatus getStatus() {
        return status;
    }

    public void setStatus(PackingWorkStatus status) {
        this.status = status;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public UUID getStartedBy() {
        return startedBy;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public UUID getCompletedBy() {
        return completedBy;
    }

    public void setCompletedBy(UUID completedBy) {
        this.completedBy = completedBy;
    }

    public List<PackingLineEntity> getLines() {
        return List.copyOf(lines);
    }
}

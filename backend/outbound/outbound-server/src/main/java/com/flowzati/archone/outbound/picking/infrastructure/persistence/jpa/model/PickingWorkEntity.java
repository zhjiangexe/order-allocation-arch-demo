package com.flowzati.archone.outbound.picking.infrastructure.persistence.jpa.model;

import com.flowzati.archone.outbound.picking.domain.enums.PickingWorkStatus;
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
@Table(name = "outbound_picking_works")
public class PickingWorkEntity {

    @Id
    private UUID id;

    @Column(name = "shipment_id", nullable = false, unique = true)
    private UUID shipmentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PickingWorkStatus status;

    @Column(name = "picker_id")
    private UUID pickerId;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "holding_place")
    private String holdingPlace;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "work_id", nullable = false)
    @OrderBy("id ASC")
    private List<PickTaskEntity> pickTasks = new ArrayList<>();

    @Version
    @Column(nullable = false)
    private Long version;

    protected PickingWorkEntity() {}

    public PickingWorkEntity(UUID id) {
        this.id = Objects.requireNonNull(id, "PickingWork ID is required");
    }

    public UUID getId() {
        return id;
    }

    public UUID getShipmentId() {
        return shipmentId;
    }

    public void setShipmentId(UUID shipmentId) {
        this.shipmentId = shipmentId;
    }

    public PickingWorkStatus getStatus() {
        return status;
    }

    public void setStatus(PickingWorkStatus status) {
        this.status = status;
    }

    public UUID getPickerId() {
        return pickerId;
    }

    public void setPickerId(UUID pickerId) {
        this.pickerId = pickerId;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public String getHoldingPlace() {
        return holdingPlace;
    }

    public void setHoldingPlace(String holdingPlace) {
        this.holdingPlace = holdingPlace;
    }

    public List<PickTaskEntity> getPickTasks() {
        return List.copyOf(pickTasks);
    }

    public void replacePickTasks(List<PickTaskEntity> pickTasks) {
        this.pickTasks.clear();
        this.pickTasks.addAll(pickTasks);
    }
}

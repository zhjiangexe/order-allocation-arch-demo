package com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.model;

import com.flowzati.archone.outbound.packing.domain.enums.CartonStatus;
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
@Table(name = "outbound_cartons")
public class CartonEntity {

    @Id
    private UUID id;

    @Column(name = "shipment_id", nullable = false)
    private UUID shipmentId;

    @Column(name = "carton_no", nullable = false, unique = true)
    private String cartonNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CartonStatus status;

    @Column(name = "carrier_id")
    private UUID carrierId;

    @Column(name = "tracking_no")
    private String trackingNo;

    @Column(name = "weight_grams")
    private Integer weightGrams;

    @Column(name = "dock_door_id")
    private UUID dockDoorId;

    @Column(name = "load_id")
    private UUID loadId;

    @Column(name = "pack_request_id", nullable = false)
    private UUID packRequestId;

    @Column(name = "packed_at", nullable = false)
    private Instant packedAt;

    @Column(name = "packed_by")
    private UUID packedBy;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "carton_id", insertable = false, updatable = false)
    @OrderBy("id.skuCode ASC")
    private List<CartonLineEntity> lines = new ArrayList<>();

    @Version
    @Column(nullable = false)
    private Long version;

    protected CartonEntity() {}

    public CartonEntity(
            UUID id,
            UUID shipmentId,
            String cartonNo,
            UUID carrierId,
            List<CartonLineEntity> lines,
            UUID packRequestId,
            Instant packedAt,
            UUID packedBy) {
        this.id = Objects.requireNonNull(id, "Carton ID is required");
        this.shipmentId = shipmentId;
        this.cartonNo = cartonNo;
        this.carrierId = carrierId;
        this.lines.addAll(lines);
        this.packRequestId = packRequestId;
        this.packedAt = packedAt;
        this.packedBy = packedBy;
    }

    public UUID getId() {
        return id;
    }

    public UUID getShipmentId() {
        return shipmentId;
    }

    public String getCartonNo() {
        return cartonNo;
    }

    public CartonStatus getStatus() {
        return status;
    }

    public void setStatus(CartonStatus status) {
        this.status = status;
    }

    public UUID getCarrierId() {
        return carrierId;
    }

    public String getTrackingNo() {
        return trackingNo;
    }

    public void setTrackingNo(String trackingNo) {
        this.trackingNo = trackingNo;
    }

    public Integer getWeightGrams() {
        return weightGrams;
    }

    public void setWeightGrams(Integer weightGrams) {
        this.weightGrams = weightGrams;
    }

    public UUID getDockDoorId() {
        return dockDoorId;
    }

    public void setDockDoorId(UUID dockDoorId) {
        this.dockDoorId = dockDoorId;
    }

    public UUID getLoadId() {
        return loadId;
    }

    public void setLoadId(UUID loadId) {
        this.loadId = loadId;
    }

    public UUID getPackRequestId() {
        return packRequestId;
    }

    public Instant getPackedAt() {
        return packedAt;
    }

    public UUID getPackedBy() {
        return packedBy;
    }

    public List<CartonLineEntity> getLines() {
        return List.copyOf(lines);
    }
}

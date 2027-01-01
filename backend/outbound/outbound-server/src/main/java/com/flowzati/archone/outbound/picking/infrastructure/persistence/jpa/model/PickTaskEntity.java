package com.flowzati.archone.outbound.picking.infrastructure.persistence.jpa.model;

import com.flowzati.archone.outbound.picking.domain.enums.PickShortageReason;
import com.flowzati.archone.outbound.picking.domain.enums.PickShortageStatus;
import com.flowzati.archone.outbound.picking.domain.enums.PickTaskStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "outbound_pick_tasks")
public class PickTaskEntity {

    @Id
    private UUID id;

    @Column(name = "order_line_id", nullable = false)
    private UUID orderLineId;

    @Column(name = "move_id", nullable = false)
    private UUID moveId;

    @Column(name = "sku_code", nullable = false)
    private String skuCode;

    @Column(name = "source_location_id", nullable = false)
    private UUID sourceLocationId;

    @Column(name = "requested_quantity", nullable = false)
    private int requestedQuantity;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Column(name = "mixed_expiry", nullable = false)
    private boolean mixedExpiry;

    @Column(name = "picked_quantity", nullable = false)
    private int pickedQuantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PickTaskStatus status;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "picked_by")
    private UUID pickedBy;

    @Column(name = "unscannable_reason")
    private String unscannableReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "shortage_reason")
    private PickShortageReason shortageReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "shortage_status")
    private PickShortageStatus shortageStatus;

    protected PickTaskEntity() {}

    public PickTaskEntity(
            UUID id,
            UUID orderLineId,
            UUID moveId,
            String skuCode,
            UUID sourceLocationId,
            int requestedQuantity,
            LocalDate expiryDate,
            boolean mixedExpiry,
            int pickedQuantity,
            PickTaskStatus status,
            Instant confirmedAt,
            UUID pickedBy,
            String unscannableReason,
            PickShortageReason shortageReason,
            PickShortageStatus shortageStatus) {
        this.id = id;
        this.orderLineId = orderLineId;
        this.moveId = moveId;
        this.skuCode = skuCode;
        this.sourceLocationId = sourceLocationId;
        this.requestedQuantity = requestedQuantity;
        this.expiryDate = expiryDate;
        this.mixedExpiry = mixedExpiry;
        this.pickedQuantity = pickedQuantity;
        this.status = status;
        this.confirmedAt = confirmedAt;
        this.pickedBy = pickedBy;
        this.unscannableReason = unscannableReason;
        this.shortageReason = shortageReason;
        this.shortageStatus = shortageStatus;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrderLineId() {
        return orderLineId;
    }

    public UUID getMoveId() {
        return moveId;
    }

    public String getSkuCode() {
        return skuCode;
    }

    public UUID getSourceLocationId() {
        return sourceLocationId;
    }

    public int getRequestedQuantity() {
        return requestedQuantity;
    }

    public LocalDate getExpiryDate() {
        return expiryDate;
    }

    public boolean isMixedExpiry() {
        return mixedExpiry;
    }

    public int getPickedQuantity() {
        return pickedQuantity;
    }

    public PickTaskStatus getStatus() {
        return status;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public UUID getPickedBy() {
        return pickedBy;
    }

    public String getUnscannableReason() {
        return unscannableReason;
    }

    public PickShortageReason getShortageReason() {
        return shortageReason;
    }

    public PickShortageStatus getShortageStatus() {
        return shortageStatus;
    }
}

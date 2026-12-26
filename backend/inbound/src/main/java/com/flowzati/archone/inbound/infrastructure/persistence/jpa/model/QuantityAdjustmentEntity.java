package com.flowzati.archone.inbound.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inbound_quantity_adjustments")
public class QuantityAdjustmentEntity {

    @Id
    private UUID id;

    @Column(name = "sku_code", nullable = false)
    private String skuCode;

    @Column(name = "quantity_before", nullable = false)
    private int quantityBefore;

    @Column(name = "quantity_after", nullable = false)
    private int quantityAfter;

    @Column(name = "reason", nullable = false)
    private String reason;

    @Column(name = "adjusted_at", nullable = false)
    private Instant adjustedAt;

    @Column(name = "adjusted_by")
    private UUID adjustedBy;

    protected QuantityAdjustmentEntity() {}

    public QuantityAdjustmentEntity(
            UUID id,
            String skuCode,
            int quantityBefore,
            int quantityAfter,
            String reason,
            Instant adjustedAt,
            UUID adjustedBy) {
        this.id = id;
        this.skuCode = skuCode;
        this.quantityBefore = quantityBefore;
        this.quantityAfter = quantityAfter;
        this.reason = reason;
        this.adjustedAt = adjustedAt;
        this.adjustedBy = adjustedBy;
    }

    public UUID getId() {
        return id;
    }

    public String getSkuCode() {
        return skuCode;
    }

    public int getQuantityBefore() {
        return quantityBefore;
    }

    public int getQuantityAfter() {
        return quantityAfter;
    }

    public String getReason() {
        return reason;
    }

    public Instant getAdjustedAt() {
        return adjustedAt;
    }

    public UUID getAdjustedBy() {
        return adjustedBy;
    }
}

package com.flowzati.archone.inbound.infrastructure.persistence.jpa.model;

import com.flowzati.archone.inbound.domain.enums.PutawayStatus;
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
@Table(name = "inbound_putaways")
public class PutawayEntity {

    @Id
    private UUID id;

    @Column(name = "sku_code", nullable = false)
    private String skuCode;

    @Column(name = "facility_id", nullable = false)
    private UUID facilityId;

    @Column(name = "location_id", nullable = false)
    private UUID locationId;

    @Column(name = "in_date", nullable = false)
    private LocalDate inDate;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private PutawayStatus status;

    @Column(name = "put_away_at", nullable = false)
    private Instant putAwayAt;

    @Column(name = "put_away_by")
    private UUID putAwayBy;

    @Column(name = "stock_update_started_at", nullable = false)
    private Instant stockUpdateStartedAt;

    protected PutawayEntity() {}

    public PutawayEntity(
            UUID id,
            String skuCode,
            UUID facilityId,
            UUID locationId,
            LocalDate inDate,
            LocalDate expiryDate,
            int quantity,
            PutawayStatus status,
            Instant putAwayAt,
            UUID putAwayBy,
            Instant stockUpdateStartedAt) {
        this.id = id;
        this.skuCode = skuCode;
        this.facilityId = facilityId;
        this.locationId = locationId;
        this.inDate = inDate;
        this.expiryDate = expiryDate;
        this.quantity = quantity;
        this.status = status;
        this.putAwayAt = putAwayAt;
        this.putAwayBy = putAwayBy;
        this.stockUpdateStartedAt = stockUpdateStartedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getSkuCode() {
        return skuCode;
    }

    public UUID getFacilityId() {
        return facilityId;
    }

    public UUID getLocationId() {
        return locationId;
    }

    public LocalDate getInDate() {
        return inDate;
    }

    public LocalDate getExpiryDate() {
        return expiryDate;
    }

    public int getQuantity() {
        return quantity;
    }

    public PutawayStatus getStatus() {
        return status;
    }

    public Instant getPutAwayAt() {
        return putAwayAt;
    }

    public UUID getPutAwayBy() {
        return putAwayBy;
    }

    public Instant getStockUpdateStartedAt() {
        return stockUpdateStartedAt;
    }
}

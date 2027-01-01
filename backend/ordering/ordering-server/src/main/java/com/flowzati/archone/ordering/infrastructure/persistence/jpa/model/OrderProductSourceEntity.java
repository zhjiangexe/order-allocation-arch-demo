package com.flowzati.archone.ordering.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "order_product_sources")
public class OrderProductSourceEntity {

    @Id
    @Column(name = "sku_id")
    private UUID skuId;

    @Column(name = "owner_id")
    private UUID ownerId;

    @Column(name = "sku_code")
    private String skuCode;

    @Column(name = "has_expiry_date")
    private boolean hasExpiryDate;

    @Column(name = "min_remaining_days")
    private int minRemainingDays;

    protected OrderProductSourceEntity() {}

    public String getSkuCode() {
        return skuCode;
    }

    public boolean hasExpiryDate() {
        return hasExpiryDate;
    }

    public int getMinRemainingDays() {
        return minRemainingDays;
    }
}

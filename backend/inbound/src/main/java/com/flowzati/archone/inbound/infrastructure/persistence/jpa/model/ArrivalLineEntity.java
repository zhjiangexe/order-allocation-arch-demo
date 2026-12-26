package com.flowzati.archone.inbound.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "inbound_arrival_lines")
public class ArrivalLineEntity {

    @EmbeddedId
    private ArrivalLinePrimaryKey id;

    @Column(name = "sku_code", nullable = false)
    private String skuCode;

    @Column(name = "accepted_quantity", nullable = false)
    private int acceptedQuantity;

    @Column(name = "damaged_quantity", nullable = false)
    private int damagedQuantity;

    protected ArrivalLineEntity() {}

    public ArrivalLineEntity(ArrivalLinePrimaryKey id, String skuCode, int acceptedQuantity, int damagedQuantity) {
        this.id = id;
        this.skuCode = skuCode;
        this.acceptedQuantity = acceptedQuantity;
        this.damagedQuantity = damagedQuantity;
    }

    public ArrivalLinePrimaryKey getId() {
        return id;
    }

    public String getSkuCode() {
        return skuCode;
    }

    public int getAcceptedQuantity() {
        return acceptedQuantity;
    }

    public int getDamagedQuantity() {
        return damagedQuantity;
    }
}

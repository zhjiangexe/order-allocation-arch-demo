package com.flowzati.archone.inbound.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "inbound_order_lines")
public class InboundOrderLineEntity {

    @EmbeddedId
    private InboundOrderLinePrimaryKey id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "sku_code", nullable = false)
    private String skuCode;

    @Column(name = "expected_quantity", nullable = false)
    private int expectedQuantity;

    protected InboundOrderLineEntity() {}

    public InboundOrderLineEntity(InboundOrderLinePrimaryKey id, UUID ownerId, String skuCode, int expectedQuantity) {
        this.id = id;
        this.ownerId = ownerId;
        this.skuCode = skuCode;
        this.expectedQuantity = expectedQuantity;
    }

    public InboundOrderLinePrimaryKey getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getSkuCode() {
        return skuCode;
    }

    public int getExpectedQuantity() {
        return expectedQuantity;
    }
}

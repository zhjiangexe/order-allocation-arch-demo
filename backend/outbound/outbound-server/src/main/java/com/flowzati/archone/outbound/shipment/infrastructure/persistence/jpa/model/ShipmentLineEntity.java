package com.flowzati.archone.outbound.shipment.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "outbound_shipment_lines")
public class ShipmentLineEntity {

    @EmbeddedId
    private ShipmentLinePrimaryKey id;

    @Column(name = "order_line_id", nullable = false)
    private UUID orderLineId;

    @Column(name = "sku_code", nullable = false)
    private String skuCode;

    @Column(nullable = false)
    private int quantity;

    protected ShipmentLineEntity() {}

    public ShipmentLineEntity(UUID orderLineId, UUID moveId, String skuCode, UUID sourceLocationId, int quantity) {
        this.orderLineId = orderLineId;
        this.id = new ShipmentLinePrimaryKey(moveId, sourceLocationId);
        this.skuCode = skuCode;
        this.quantity = quantity;
    }

    public UUID getOrderLineId() {
        return orderLineId;
    }

    public UUID getMoveId() {
        return id.getMoveId();
    }

    public String getSkuCode() {
        return skuCode;
    }

    public UUID getSourceLocationId() {
        return id.getSourceLocationId();
    }

    public int getQuantity() {
        return quantity;
    }
}

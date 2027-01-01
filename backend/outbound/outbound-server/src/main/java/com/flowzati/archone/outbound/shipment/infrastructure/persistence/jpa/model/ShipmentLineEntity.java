package com.flowzati.archone.outbound.shipment.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "outbound_shipment_lines")
public class ShipmentLineEntity {

    @Id
    @Column(name = "move_id")
    private UUID moveId;

    @Column(name = "order_line_id", nullable = false)
    private UUID orderLineId;

    @Column(name = "sku_code", nullable = false)
    private String skuCode;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "min_remaining_days", updatable = false)
    private Integer minRemainingDays;

    protected ShipmentLineEntity() {}

    public ShipmentLineEntity(UUID orderLineId, UUID moveId, String skuCode, int quantity, Integer minRemainingDays) {
        this.orderLineId = orderLineId;
        this.moveId = moveId;
        this.skuCode = skuCode;
        this.quantity = quantity;
        this.minRemainingDays = minRemainingDays;
    }

    public Integer getMinRemainingDays() {
        return minRemainingDays;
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

    public int getQuantity() {
        return quantity;
    }
}

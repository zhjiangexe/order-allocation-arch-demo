package com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "outbound_carton_lines")
public class CartonLineEntity {

    @EmbeddedId
    private CartonLinePrimaryKey id;

    @Column(nullable = false)
    private int quantity;

    protected CartonLineEntity() {}

    public CartonLineEntity(UUID cartonId, String skuCode, int quantity) {
        this.id = new CartonLinePrimaryKey(cartonId, skuCode);
        this.quantity = quantity;
    }

    public String getSkuCode() {
        return id.skuCode();
    }

    public int getQuantity() {
        return quantity;
    }
}

package com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "outbound_packing_lines")
public class PackingLineEntity {

    @EmbeddedId
    private PackingLinePrimaryKey id;

    @Column(nullable = false)
    private int quantity;

    protected PackingLineEntity() {}

    public PackingLineEntity(UUID workId, String skuCode, int quantity) {
        this.id = new PackingLinePrimaryKey(workId, skuCode);
        this.quantity = quantity;
    }

    public String getSkuCode() {
        return id.skuCode();
    }

    public int getQuantity() {
        return quantity;
    }
}

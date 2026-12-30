package com.flowzati.archone.outbound.shipment.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** {@code outbound_shipment_lines} 的複合主鍵（搬運＋儲位）；以 {@code @EmbeddedId} 使用。 */
@Embeddable
public class ShipmentLinePrimaryKey implements Serializable {

    @Column(name = "move_id", nullable = false)
    private UUID moveId;

    @Column(name = "source_location_id", nullable = false)
    private UUID sourceLocationId;

    protected ShipmentLinePrimaryKey() {}

    public ShipmentLinePrimaryKey(UUID moveId, UUID sourceLocationId) {
        this.moveId = moveId;
        this.sourceLocationId = sourceLocationId;
    }

    public UUID getMoveId() {
        return moveId;
    }

    public UUID getSourceLocationId() {
        return sourceLocationId;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ShipmentLinePrimaryKey that)) {
            return false;
        }
        return Objects.equals(moveId, that.moveId) && Objects.equals(sourceLocationId, that.sourceLocationId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(moveId, sourceLocationId);
    }
}

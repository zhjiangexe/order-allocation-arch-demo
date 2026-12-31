package com.flowzati.archone.outbound.process.application.invocation;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 一個波次已放行：放行其中每張出貨單。
 *
 * @param releasedBy 放行的人；系統放行是 {@code null}
 */
public record ReleaseShipmentsCommand(UUID waveId, List<UUID> shipmentIds, Instant releasedAt, UUID releasedBy) {

    public ReleaseShipmentsCommand {
        if (waveId == null || shipmentIds == null || releasedAt == null) {
            throw new IllegalArgumentException("Wave, shipments and release time are required");
        }
        shipmentIds = List.copyOf(shipmentIds);
    }
}

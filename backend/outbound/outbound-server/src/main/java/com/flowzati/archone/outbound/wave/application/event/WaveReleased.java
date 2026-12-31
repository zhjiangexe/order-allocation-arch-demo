package com.flowzati.archone.outbound.wave.application.event;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 一個波次已放行；其中每張出貨單接著要標記為已放行。
 *
 * @param releasedBy 放行的人；系統放行是 {@code null}
 */
public record WaveReleased(UUID waveId, List<UUID> shipmentIds, Instant releasedAt, UUID releasedBy) {

    public WaveReleased {
        if (waveId == null || shipmentIds == null || shipmentIds.isEmpty() || releasedAt == null) {
            throw new IllegalArgumentException("WaveReleased requires wave, shipments and release time");
        }
        shipmentIds = List.copyOf(shipmentIds);
    }
}

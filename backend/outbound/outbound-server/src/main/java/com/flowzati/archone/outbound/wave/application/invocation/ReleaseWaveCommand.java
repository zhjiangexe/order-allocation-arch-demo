package com.flowzati.archone.outbound.wave.application.invocation;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 放行一批出貨單，這一次放行就是一個波次。
 *
 * @param waveId 由呼叫端產生；同一個 ID 重送不會再放行一次
 * @param ownerId 選單時用的貨主條件；沒有選是 {@code null}
 * @param dispatchByCutoff 選單時用的出貨期限條件；沒有選是 {@code null}
 * @param releasedBy 放行的人；系統放行是 {@code null}
 */
public record ReleaseWaveCommand(
        UUID waveId,
        UUID facilityId,
        UUID ownerId,
        Instant dispatchByCutoff,
        List<UUID> shipmentIds,
        Instant releasedAt,
        UUID releasedBy) {

    public ReleaseWaveCommand {
        if (waveId == null || facilityId == null || releasedAt == null) {
            throw new IllegalArgumentException("Wave release requires a wave ID, a facility and a release time");
        }
        if (shipmentIds == null || shipmentIds.isEmpty()) {
            throw new IllegalArgumentException("Wave release requires at least one Shipment");
        }
        shipmentIds = List.copyOf(shipmentIds);
        if (shipmentIds.stream().anyMatch(Objects::isNull) || new HashSet<>(shipmentIds).size() != shipmentIds.size()) {
            throw new IllegalArgumentException("Wave release requires unique non-null Shipment IDs");
        }
    }
}

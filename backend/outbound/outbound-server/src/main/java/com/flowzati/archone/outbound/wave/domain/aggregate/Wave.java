package com.flowzati.archone.outbound.wave.domain.aggregate;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/**
 * 一次放行的紀錄：誰、何時、選了什麼條件、放行哪些出貨單。寫入後不再改變。
 *
 * <p>波次只管放行，不決定之後怎麼揀；出貨單收回後不再指向波次，但曾經由哪一波放行仍留在這裡。
 *
 * @param ownerId 放行時選的貨主；沒有選是 {@code null}
 * @param dispatchByCutoff 放行時選的出貨期限；沒有選是 {@code null}
 * @param releasedBy 放行的人；系統放行是 {@code null}
 */
public record Wave(
        UUID id,
        UUID facilityId,
        UUID ownerId,
        Instant dispatchByCutoff,
        List<UUID> shipmentIds,
        Instant releasedAt,
        UUID releasedBy) {

    public Wave {
        if (id == null || facilityId == null || releasedAt == null) {
            throw new IllegalArgumentException("Wave requires an ID, a facility and a release time");
        }
        if (shipmentIds == null || shipmentIds.isEmpty()) {
            throw new IllegalArgumentException("Wave requires at least one Shipment");
        }
        shipmentIds = List.copyOf(shipmentIds);
        if (new HashSet<>(shipmentIds).size() != shipmentIds.size()) {
            throw new IllegalArgumentException("Wave cannot contain the same Shipment twice");
        }
    }
}

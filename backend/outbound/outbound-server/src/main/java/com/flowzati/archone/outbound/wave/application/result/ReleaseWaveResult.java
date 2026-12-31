package com.flowzati.archone.outbound.wave.application.result;

import java.util.List;
import java.util.UUID;

/**
 * 一次放行的結果。
 *
 * @param releasedShipmentIds 這個波次放行的出貨單
 * @param skippedShipmentIds 選到但沒有放行的出貨單：送出前已被別人放行或取消
 */
public record ReleaseWaveResult(UUID waveId, List<UUID> releasedShipmentIds, List<UUID> skippedShipmentIds) {

    public ReleaseWaveResult {
        releasedShipmentIds = List.copyOf(releasedShipmentIds);
        skippedShipmentIds = List.copyOf(skippedShipmentIds);
    }
}

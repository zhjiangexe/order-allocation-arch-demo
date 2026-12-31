package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.wave.application.result.ReleaseWaveResult;
import java.util.List;
import java.util.UUID;

/** @param skippedShipmentIds 選到但沒有放行的出貨單：送出前已被別人放行或取消 */
public record ReleaseWaveResponse(UUID waveId, List<UUID> releasedShipmentIds, List<UUID> skippedShipmentIds) {

    public static ReleaseWaveResponse from(ReleaseWaveResult result) {
        return new ReleaseWaveResponse(result.waveId(), result.releasedShipmentIds(), result.skippedShipmentIds());
    }
}

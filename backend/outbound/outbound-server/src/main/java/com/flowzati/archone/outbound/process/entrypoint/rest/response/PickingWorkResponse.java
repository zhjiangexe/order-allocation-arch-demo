package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.process.application.result.PickingWorkView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * @param externalOrderNo 貨主給這張訂單的單號
 * @param pickerId 現在由誰揀；沒有登入功能的部署為 {@code null}
 * @param stoppedByCancellation 這張出貨單已申請取消或已取消，不能再揀
 * @param holdingPlace 缺貨停下來過的單，先前已揀的貨放在哪裡；其他為 {@code null}
 */
public record PickingWorkResponse(
        UUID pickingWorkId,
        UUID shipmentId,
        UUID orderId,
        String externalOrderNo,
        UUID ownerId,
        UUID facilityId,
        Instant dispatchBy,
        String status,
        UUID pickerId,
        Instant startedAt,
        String holdingPlace,
        boolean stoppedByCancellation,
        List<PickTaskResponse> pickTasks) {

    public static PickingWorkResponse from(PickingWorkView work) {
        return new PickingWorkResponse(
                work.pickingWorkId(),
                work.shipmentId(),
                work.orderId(),
                work.externalOrderNo(),
                work.ownerId(),
                work.facilityId(),
                work.dispatchBy(),
                work.status(),
                work.pickerId(),
                work.startedAt(),
                work.holdingPlace(),
                work.stoppedByCancellation(),
                work.pickTasks().stream().map(PickTaskResponse::from).toList());
    }
}

package com.flowzati.archone.outbound.process.application.result;

import com.flowzati.archone.outbound.picking.application.result.PickTaskView;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 揀貨畫面上的一張工作：哪一張單、要到哪些儲位拿什麼。
 *
 * @param externalOrderNo 貨主給這張訂單的單號
 * @param pickerId 現在由誰揀；沒有登入功能的部署為 {@code null}
 * @param stoppedByCancellation 這張出貨單已申請取消或已取消，不能再揀
 * @param holdingPlace 缺貨停下來過的單，先前已揀的貨放在哪裡；其他為 {@code null}
 */
public record PickingWorkView(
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
        List<PickTaskView> pickTasks) {

    public PickingWorkView {
        pickTasks = List.copyOf(pickTasks);
    }

    public static PickingWorkView from(Shipment shipment, PickingWork work) {
        return new PickingWorkView(
                work.id(),
                shipment.id(),
                shipment.orderId(),
                shipment.externalOrderNo(),
                shipment.ownerId(),
                shipment.facilityId(),
                shipment.dispatchBy(),
                work.status().name(),
                work.pickerId(),
                work.startedAt(),
                work.holdingPlace(),
                shipment.isStoppedByCancellation(),
                work.pickTasks().stream().map(PickTaskView::from).toList());
    }
}

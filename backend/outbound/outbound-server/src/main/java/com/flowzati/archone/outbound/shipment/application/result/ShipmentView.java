package com.flowzati.archone.outbound.shipment.application.result;

import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.packing.domain.enums.CartonStatus;
import com.flowzati.archone.outbound.packing.domain.valueobject.CartonLine;
import com.flowzati.archone.outbound.picking.application.result.PickTaskView;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** DEMO 履約追蹤使用的 Outbound Shipment 唯讀視圖。 */
public record ShipmentView(
        UUID shipmentId,
        UUID stockOperationId,
        UUID orderId,
        UUID ownerId,
        UUID facilityId,
        String status,
        UUID waveId,
        Instant createdAt,
        Instant dispatchBy,
        int releasePriority,
        UUID cancellationRequestId,
        Instant cancellationRequestedAt,
        String cancellationReason,
        Instant cancelledAt,
        String cancellationState,
        List<ShipmentLineView> lines,
        List<PickTaskView> pickTasks,
        List<CartonView> cartons,
        ShipmentLoadView load) {

    public ShipmentView {
        lines = List.copyOf(lines);
        pickTasks = List.copyOf(pickTasks);
        cartons = List.copyOf(cartons);
    }

    /**
     * @param cartons 這張出貨單的箱子；包裝時移除的不列出
     * @param load 排在哪班車上；還沒排，或訂單取消了，為 {@code null}
     */
    public static ShipmentView from(
            Shipment shipment, PickingWork pickingWork, List<Carton> cartons, ShipmentLoadView load) {
        List<PickTask> pickTasks = pickingWork == null ? List.of() : pickingWork.pickTasks();
        return new ShipmentView(
                shipment.id(),
                shipment.stockOperationId(),
                shipment.orderId(),
                shipment.ownerId(),
                shipment.facilityId(),
                shipment.status().name(),
                shipment.waveId(),
                shipment.createdAt(),
                shipment.dispatchBy(),
                shipment.releasePriority(),
                shipment.cancellationRequestId(),
                shipment.cancellationRequestedAt(),
                shipment.cancellationReason(),
                shipment.cancelledAt(),
                shipment.cancellationStateValue().map(Enum::name).orElse(null),
                shipment.lines().stream()
                        .map(line -> new ShipmentLineView(
                                line.orderLineId(), line.moveId(), line.skuCode(), line.quantity()))
                        .toList(),
                pickTasks.stream().map(PickTaskView::from).toList(),
                cartons.stream()
                        .filter(carton -> carton.status() != CartonStatus.REMOVED)
                        .map(carton -> new CartonView(
                                carton.cartonNo(),
                                carton.status().name(),
                                carton.trackingNo(),
                                carton.weightGrams(),
                                carton.lines()))
                        .toList(),
                load);
    }

    /** 一個箱子：箱號、物流單號、重量與內容。 */
    public record CartonView(
            String cartonNo, String status, String trackingNo, Integer weightGrams, List<CartonLine> lines) {
        public CartonView {
            lines = List.copyOf(lines);
        }
    }
}

package com.flowzati.archone.outbound.process.application.result;

import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.packing.domain.aggregate.PackingWork;
import com.flowzati.archone.outbound.packing.domain.valueobject.CarrierRequirements;
import com.flowzati.archone.outbound.packing.domain.valueobject.CartonLine;
import com.flowzati.archone.outbound.packing.domain.valueobject.PackingLine;
import com.flowzati.archone.outbound.packing.domain.valueobject.PackingProblem;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 包裝畫面上的一張出貨單：要裝什麼、已經裝了哪些箱子、還有什麼問題沒解決。
 *
 * @param stoppedByCancellation 這張出貨單已申請取消或已取消，不能再包
 * @param status {@code NOT_STARTED}（還沒有人開始）或包裝工作的狀態
 * @param weightRequired 物流商要求每一箱都要有重量
 * @param sharedTrackingNoAllowed 同一張單的多個箱子可以共用一個物流單號
 * @param cartons 所有箱子，含已移除與已取消的，依箱號排序
 * @param problems 完成包裝前要解決的問題；不在包裝中時是空的
 */
public record PackingView(
        UUID shipmentId,
        UUID orderId,
        String externalOrderNo,
        UUID ownerId,
        UUID facilityId,
        Instant dispatchBy,
        String deliveryMethod,
        UUID carrierId,
        String shipToZone,
        String shipToAddress,
        String shipmentStatus,
        boolean stoppedByCancellation,
        String status,
        Instant startedAt,
        UUID startedBy,
        Instant completedAt,
        UUID completedBy,
        boolean weightRequired,
        boolean sharedTrackingNoAllowed,
        List<Line> lines,
        List<CartonView> cartons,
        List<PackingProblem> problems) {

    public static final String NOT_STARTED = "NOT_STARTED";

    public PackingView {
        lines = List.copyOf(lines);
        cartons = List.copyOf(cartons);
        problems = List.copyOf(problems);
    }

    /**
     * @param work 還沒有人開始包裝時為 {@code null}
     * @param lines 要裝的內容：開始後是包裝工作記下的，開始前是目前揀到的
     */
    public static PackingView from(
            Shipment shipment,
            PackingWork work,
            List<PackingLine> lines,
            List<Carton> cartons,
            CarrierRequirements requirements,
            List<PackingProblem> problems) {
        Map<String, Integer> packed = new HashMap<>();
        cartons.stream()
                .filter(Carton::isPacked)
                .flatMap(carton -> carton.lines().stream())
                .forEach(line -> packed.merge(line.skuCode(), line.quantity(), Integer::sum));
        int packedCartonCount = (int) cartons.stream().filter(Carton::isPacked).count();
        List<CartonView> cartonViews = new ArrayList<>();
        int sequenceNo = 0;
        for (Carton carton : cartons) {
            cartonViews.add(CartonView.from(carton, carton.isPacked() ? ++sequenceNo : null, packedCartonCount));
        }
        return new PackingView(
                shipment.id(),
                shipment.orderId(),
                shipment.externalOrderNo(),
                shipment.ownerId(),
                shipment.facilityId(),
                shipment.dispatchBy(),
                shipment.deliveryMethod().name(),
                shipment.carrierId(),
                shipment.shipTo().zone(),
                shipment.shipTo().address(),
                shipment.status().name(),
                shipment.isStoppedByCancellation(),
                work == null ? NOT_STARTED : work.status().name(),
                work == null ? null : work.startedAt(),
                work == null ? null : work.startedBy(),
                work == null ? null : work.completedAt(),
                work == null ? null : work.completedBy(),
                requirements.weightRequired(),
                requirements.sharedTrackingNoAllowed(),
                lines.stream()
                        .map(line -> new Line(line.skuCode(), line.quantity(), packed.getOrDefault(line.skuCode(), 0)))
                        .toList(),
                cartonViews,
                problems);
    }

    /**
     * @param pickedQuantity 揀到的數量，也就是要裝的數量
     * @param packedQuantity 已經裝進箱子的數量，不含已移除的箱子
     */
    public record Line(String skuCode, int pickedQuantity, int packedQuantity) {}

    /**
     * @param sequenceNo 第幾箱，只算還在的箱子；已移除或已取消為 {@code null}
     * @param cartonCount 共幾箱，只算還在的箱子
     * @param packedBy 裝箱的人；系統或沒有登入功能的部署為 {@code null}
     */
    public record CartonView(
            UUID cartonId,
            String cartonNo,
            String status,
            Integer sequenceNo,
            int cartonCount,
            String trackingNo,
            Integer weightGrams,
            Instant packedAt,
            UUID packedBy,
            List<CartonLine> lines) {

        static CartonView from(Carton carton, Integer sequenceNo, int cartonCount) {
            return new CartonView(
                    carton.id(),
                    carton.cartonNo(),
                    carton.status().name(),
                    sequenceNo,
                    cartonCount,
                    carton.trackingNo(),
                    carton.weightGrams(),
                    carton.packedAt(),
                    carton.packedBy(),
                    carton.lines());
        }
    }
}

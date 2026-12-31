package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.process.application.result.PackingView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 包裝畫面上的一張出貨單。
 *
 * @param deliveryMethod 貨怎麼離開倉庫：{@code CARRIER}、{@code OWN_FLEET} 或 {@code OWNER_PICKUP}
 * @param carrierId 交給物流商時是哪一家；其他方式為 {@code null}
 * @param stoppedByCancellation 這張出貨單已申請取消或已取消，不能再包
 * @param status {@code NOT_STARTED}、{@code IN_PROGRESS}、{@code COMPLETED} 或 {@code CANCELLED}
 * @param startedBy 開始的人；系統或沒有登入功能的部署為 {@code null}
 * @param weightRequired 物流商要求每一箱都要有重量
 * @param sharedTrackingNoAllowed 同一張單的多個箱子可以共用一個物流單號
 * @param cartons 所有箱子，含已移除與已取消的，依箱號排序
 * @param problems 完成包裝前要解決的問題；不在包裝中時是空的
 */
public record PackingResponse(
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
        List<CartonResponse> cartons,
        List<Problem> problems) {

    public static PackingResponse from(PackingView packing) {
        return new PackingResponse(
                packing.shipmentId(),
                packing.orderId(),
                packing.externalOrderNo(),
                packing.ownerId(),
                packing.facilityId(),
                packing.dispatchBy(),
                packing.deliveryMethod(),
                packing.carrierId(),
                packing.shipToZone(),
                packing.shipToAddress(),
                packing.shipmentStatus(),
                packing.stoppedByCancellation(),
                packing.status(),
                packing.startedAt(),
                packing.startedBy(),
                packing.completedAt(),
                packing.completedBy(),
                packing.weightRequired(),
                packing.sharedTrackingNoAllowed(),
                packing.lines().stream()
                        .map(line -> new Line(line.skuCode(), line.pickedQuantity(), line.packedQuantity()))
                        .toList(),
                packing.cartons().stream().map(CartonResponse::from).toList(),
                packing.problems().stream()
                        .map(problem -> new Problem(
                                problem.type().name(),
                                problem.skuCode(),
                                problem.pickedQuantity(),
                                problem.packedQuantity(),
                                problem.cartonNo(),
                                problem.trackingNo()))
                        .toList());
    }

    /**
     * @param pickedQuantity 揀到的數量，也就是要裝的數量
     * @param packedQuantity 已經裝進箱子的數量，不含已移除的箱子
     */
    public record Line(String skuCode, int pickedQuantity, int packedQuantity) {}

    /**
     * @param status {@code PACKED}、{@code REMOVED} 或 {@code CANCELLED}
     * @param sequenceNo 第幾箱，只算還在的箱子；已移除或已取消為 {@code null}
     * @param cartonCount 共幾箱，只算還在的箱子
     * @param weightGrams 重量（公克）；還沒填為 {@code null}
     * @param packedBy 裝箱的人；系統或沒有登入功能的部署為 {@code null}
     */
    public record CartonResponse(
            UUID cartonId,
            String cartonNo,
            String status,
            Integer sequenceNo,
            int cartonCount,
            String trackingNo,
            Integer weightGrams,
            Instant packedAt,
            UUID packedBy,
            List<CartonLineResponse> lines) {

        static CartonResponse from(PackingView.CartonView carton) {
            return new CartonResponse(
                    carton.cartonId(),
                    carton.cartonNo(),
                    carton.status(),
                    carton.sequenceNo(),
                    carton.cartonCount(),
                    carton.trackingNo(),
                    carton.weightGrams(),
                    carton.packedAt(),
                    carton.packedBy(),
                    carton.lines().stream()
                            .map(line -> new CartonLineResponse(line.skuCode(), line.quantity()))
                            .toList());
        }
    }

    public record CartonLineResponse(String skuCode, int quantity) {}

    /**
     * @param type {@code QUANTITY_MISMATCH}（裝箱數量不等於揀到的數量）、{@code WEIGHT_MISSING}（這一箱沒有重量）或
     *     {@code TRACKING_NO_SHARED}（物流商要求每一箱各自的物流單號）
     */
    public record Problem(
            String type,
            String skuCode,
            Integer pickedQuantity,
            Integer packedQuantity,
            String cartonNo,
            String trackingNo) {}
}

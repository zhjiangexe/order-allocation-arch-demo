package com.flowzati.archone.outbound.process.application.result;

import com.flowzati.archone.outbound.putback.domain.enums.PutbackWorkStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * 放回畫面上的一張取消的單。
 *
 * @param holdingPlace 缺貨停下來過的單，當時已揀的貨放在哪裡；其他為 {@code null}
 * @param cartons 已經裝箱的貨在哪些箱子裡；只有還沒找到貨時才有，找到後箱子就算拆掉了
 */
public record PutbackWorkView(
        UUID putbackWorkId,
        UUID shipmentId,
        UUID orderId,
        String externalOrderNo,
        UUID ownerId,
        UUID facilityId,
        PutbackWorkStatus status,
        Instant cancellationRequestedAt,
        String cancellationReason,
        String holdingPlace,
        List<Line> lines,
        List<PackedCarton> cartons) {

    public PutbackWorkView {
        lines = List.copyOf(lines);
        cartons = List.copyOf(cartons);
    }

    public PutbackWorkView with(List<Line> lines, List<PackedCarton> cartons) {
        return new PutbackWorkView(
                putbackWorkId,
                shipmentId,
                orderId,
                externalOrderNo,
                ownerId,
                facilityId,
                status,
                cancellationRequestedAt,
                cancellationReason,
                holdingPlace,
                lines,
                cartons);
    }

    /**
     * @param foundQuantity 還沒回報找到貨時為 {@code null}
     * @param pickedBy 揀走的人；系統模擬或沒有登入功能的部署為 {@code null}
     */
    public record Line(
            UUID pickTaskId,
            String skuCode,
            UUID sourceLocationId,
            LocalDate expiryDate,
            int pickedQuantity,
            Integer foundQuantity,
            int putBackQuantity,
            int unreturnedQuantity,
            UUID pickedBy,
            Instant pickedAt) {}

    /**
     * @param dockDoorCode 箱子在哪個門口；還在包裝區時為 {@code null}
     * @param loaded 已經搬上車
     */
    public record PackedCarton(String cartonNo, String dockDoorCode, boolean loaded) {}
}

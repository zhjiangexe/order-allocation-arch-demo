package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.process.application.result.PutbackWorkView;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * @param status {@code FINDING} 還沒找到貨；{@code PUTTING_BACK} 等人放回；{@code COMPLETED} 處理完
 * @param holdingPlace 缺貨停下來過的單，當時已揀的貨放在哪裡；其他為 {@code null}
 * @param cartons 已經裝箱的貨在哪些箱子裡；只有還沒找到貨時才有
 */
public record PutbackWorkResponse(
        UUID putbackWorkId,
        UUID shipmentId,
        UUID orderId,
        String externalOrderNo,
        UUID ownerId,
        UUID facilityId,
        String status,
        Instant cancellationRequestedAt,
        String cancellationReason,
        String holdingPlace,
        List<Line> lines,
        List<PackedCarton> cartons) {

    public static PutbackWorkResponse from(PutbackWorkView work) {
        return new PutbackWorkResponse(
                work.putbackWorkId(),
                work.shipmentId(),
                work.orderId(),
                work.externalOrderNo(),
                work.ownerId(),
                work.facilityId(),
                work.status().name(),
                work.cancellationRequestedAt(),
                work.cancellationReason(),
                work.holdingPlace(),
                work.lines().stream().map(Line::from).toList(),
                work.cartons().stream().map(PackedCarton::from).toList());
    }

    /** @param foundQuantity 還沒回報找到貨時為 {@code null} */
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
            Instant pickedAt) {

        private static Line from(PutbackWorkView.Line line) {
            return new Line(
                    line.pickTaskId(),
                    line.skuCode(),
                    line.sourceLocationId(),
                    line.expiryDate(),
                    line.pickedQuantity(),
                    line.foundQuantity(),
                    line.putBackQuantity(),
                    line.unreturnedQuantity(),
                    line.pickedBy(),
                    line.pickedAt());
        }
    }

    /** @param dockDoorCode 箱子在哪個門口；還在包裝區時為 {@code null} */
    public record PackedCarton(String cartonNo, String dockDoorCode, boolean loaded) {

        private static PackedCarton from(PutbackWorkView.PackedCarton carton) {
            return new PackedCarton(carton.cartonNo(), carton.dockDoorCode(), carton.loaded());
        }
    }
}

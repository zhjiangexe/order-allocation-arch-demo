package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.picking.application.result.PickTaskView;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * @param expiryDate 要拿的效期；沒有效期的商品為 {@code null}
 * @param mixedExpiry 這個儲位同一個商品還有別的效期，拿的時候要確認效期
 * @param pickedBy 確認這一筆的人；沒有登入功能的部署或還沒確認時為 {@code null}
 * @param unscannableReason 掃不了改用手動確認的原因；有掃描時為 {@code null}
 * @param shortageReason 拿到的比要拿的少時，是找不到還是壞了；其他為 {@code null}
 * @param shortageStatus 缺的數量怎麼辦：正在找別格的貨、已改從別格拿、等補貨；沒有缺為 {@code null}
 */
public record PickTaskResponse(
        UUID pickTaskId,
        String skuCode,
        UUID sourceLocationId,
        int requestedQuantity,
        LocalDate expiryDate,
        boolean mixedExpiry,
        int pickedQuantity,
        String status,
        Instant confirmedAt,
        UUID pickedBy,
        String unscannableReason,
        String shortageReason,
        String shortageStatus) {

    public static PickTaskResponse from(PickTaskView task) {
        return new PickTaskResponse(
                task.pickTaskId(),
                task.skuCode(),
                task.sourceLocationId(),
                task.requestedQuantity(),
                task.expiryDate(),
                task.mixedExpiry(),
                task.pickedQuantity(),
                task.status(),
                task.confirmedAt(),
                task.pickedBy(),
                task.unscannableReason(),
                task.shortageReason(),
                task.shortageStatus());
    }
}

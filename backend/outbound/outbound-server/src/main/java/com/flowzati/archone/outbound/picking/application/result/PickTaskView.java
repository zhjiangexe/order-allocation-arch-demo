package com.flowzati.archone.outbound.picking.application.result;

import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Outbound 實揀任務的唯讀表示。
 *
 * @param expiryDate 要拿的效期；沒有效期的商品為 {@code null}
 * @param mixedExpiry 這個儲位同一個商品還有別的效期，拿的時候要確認效期
 * @param pickedBy 確認這一筆的人；系統確認、沒有登入功能的部署或還沒確認時為 {@code null}
 * @param unscannableReason 掃不了改用手動確認的原因；有掃描時為 {@code null}
 * @param shortageReason 拿到的比要拿的少時，是找不到還是壞了；其他為 {@code null}
 * @param shortageStatus 缺的數量怎麼辦：正在找別格的貨、已改從別格拿、等補貨；沒有缺為 {@code null}
 */
public record PickTaskView(
        UUID pickTaskId,
        UUID orderLineId,
        UUID moveId,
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

    public static PickTaskView from(PickTask task) {
        return new PickTaskView(
                task.id(),
                task.orderLineId(),
                task.moveId(),
                task.skuCode(),
                task.sourceLocationId(),
                task.requestedQuantity(),
                task.expiryDate(),
                task.mixedExpiry(),
                task.pickedQuantity(),
                task.status().name(),
                task.confirmedAt(),
                task.pickedBy(),
                task.unscannableReason(),
                task.shortage() == null ? null : task.shortage().reason().name(),
                task.shortage() == null ? null : task.shortage().status().name());
    }
}

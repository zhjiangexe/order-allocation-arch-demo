package com.flowzati.archone.inventory.movement.domain.valueobject;

import com.flowzati.archone.inventory.movement.domain.enums.PickShortageReason;
import com.flowzati.archone.inventory.movement.domain.enums.PickShortageStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * 揀貨時缺的數量：原本指定的儲位拿不到，要改從別格拿，或等補貨。
 *
 * @param pickTaskId 倉庫的哪一筆揀貨，同一筆只會回報一次
 * @param locationId 缺貨的那一格
 * @param recountId 因此要複查的那一格
 * @param reportedBy 回報的人；沒有登入功能的部署為 {@code null}
 */
public record PickShortage(
        UUID pickTaskId,
        UUID stockOperationId,
        UUID moveId,
        UUID locationId,
        UUID recountId,
        int quantity,
        PickShortageReason reason,
        PickShortageStatus status,
        Instant reportedAt,
        UUID reportedBy) {

    public PickShortage {
        if (pickTaskId == null
                || stockOperationId == null
                || moveId == null
                || locationId == null
                || recountId == null
                || reason == null
                || status == null
                || reportedAt == null) {
            throw new IllegalArgumentException(
                    "Pick shortage requires pick task, operation, move, location, recount, reason, status and time");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Short quantity must be positive");
        }
    }

    /** 是不是同一筆揀貨。不比整筆內容：存進資料庫的時間精度較低，剛回報的和讀回來的會不相等。 */
    public boolean isSamePick(PickShortage other) {
        return pickTaskId.equals(other.pickTaskId);
    }
}

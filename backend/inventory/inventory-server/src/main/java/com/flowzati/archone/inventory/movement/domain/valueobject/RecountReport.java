package com.flowzati.archone.inventory.movement.domain.valueobject;

import com.flowzati.archone.inventory.movement.domain.enums.RecountCause;
import java.time.Instant;
import java.util.UUID;

/**
 * 有人回報一格的數量不對。
 *
 * @param id 揀貨時的回報用那一筆揀貨任務的編號，取消後沒放回的用倉庫那一筆回報的編號，其他由畫面產生；同一筆只記一次
 * @param quantity 缺幾件或幾件沒放回；只是說數量不對時為 {@code null}
 * @param reason 揀貨時缺貨不用寫，其他一定要有
 * @param reportedBy 沒有登入功能的部署為 {@code null}
 */
public record RecountReport(
        UUID id, RecountCause cause, Integer quantity, String reason, Instant reportedAt, UUID reportedBy) {

    public RecountReport {
        if (id == null || cause == null || reportedAt == null) {
            throw new IllegalArgumentException("A recount report requires an ID, a cause and a time");
        }
        if (cause == RecountCause.REQUESTED ? quantity != null : quantity == null || quantity <= 0) {
            throw new IllegalArgumentException("Every report except a recount request states a quantity");
        }
        if ((cause == RecountCause.REQUESTED || cause == RecountCause.UNRETURNED)
                && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("State why the location must be recounted");
        }
    }
}

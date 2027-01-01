package com.flowzati.archone.inventory.movement.domain.valueobject;

import com.flowzati.archone.inventory.movement.domain.enums.RecountCause;
import java.time.Instant;
import java.util.UUID;

/**
 * 有人回報一格的數量不對。
 *
 * @param id 揀貨時的回報用那一筆揀貨任務的編號，其他由畫面產生；同一筆只記一次
 * @param quantity 揀貨時缺幾件；只是說數量不對時為 {@code null}
 * @param reportedBy 沒有登入功能的部署為 {@code null}
 */
public record RecountReport(
        UUID id, RecountCause cause, Integer quantity, String reason, Instant reportedAt, UUID reportedBy) {

    public RecountReport {
        if (id == null || cause == null || reportedAt == null) {
            throw new IllegalArgumentException("A recount report requires an ID, a cause and a time");
        }
        if (cause == RecountCause.REQUESTED ? quantity != null : quantity == null || quantity <= 0) {
            throw new IllegalArgumentException("Only shortages found while picking state a quantity");
        }
        if (cause == RecountCause.REQUESTED && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("State why the location must be recounted");
        }
    }
}

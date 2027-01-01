package com.flowzati.archone.inventory.movement.domain.valueobject;

import com.flowzati.archone.inventory.movement.domain.enums.StockCountStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 一個人到架上數到的結果。記的是和帳上差幾件，不是最後該剩幾件：等別人確認的期間仍可能有貨進出。
 *
 * @param countId 由畫面產生，重送時相同
 * @param confirmationRequired 差太多，數的人不能自己確認
 * @param countedBy 沒有登入功能的部署為 {@code null}
 */
public record StockCount(
        UUID countId,
        UUID recountId,
        StockCountStatus status,
        boolean confirmationRequired,
        List<StockCountLine> lines,
        String note,
        Instant countedAt,
        UUID countedBy,
        Instant decidedAt,
        UUID decidedBy,
        String rejectionReason) {

    public StockCount {
        if (countId == null || recountId == null || status == null || countedAt == null) {
            throw new IllegalArgumentException("A stock count requires an ID, a recount, a status and a time");
        }
        lines = List.copyOf(lines);
    }

    public static StockCount of(
            UUID countId,
            UUID recountId,
            boolean confirmationRequired,
            List<StockCountLine> lines,
            String note,
            Instant countedAt,
            UUID countedBy) {
        return new StockCount(
                countId,
                recountId,
                confirmationRequired ? StockCountStatus.AWAITING_CONFIRMATION : StockCountStatus.APPLIED,
                confirmationRequired,
                lines,
                note,
                countedAt,
                countedBy,
                null,
                null,
                null);
    }

    public StockCount confirm(Instant confirmedAt, UUID userId) {
        return decide(StockCountStatus.APPLIED, confirmedAt, userId, null);
    }

    public StockCount reject(Instant rejectedAt, UUID userId, String reason) {
        return decide(StockCountStatus.REJECTED, rejectedAt, userId, reason);
    }

    private StockCount decide(StockCountStatus decision, Instant at, UUID userId, String reason) {
        if (status != StockCountStatus.AWAITING_CONFIRMATION) {
            throw new IllegalStateException("The stock count is not waiting for confirmation: " + countId);
        }
        return new StockCount(
                countId, recountId, decision, true, lines, note, countedAt, countedBy, at, userId, reason);
    }

    /** 多的和少的都算，不互相抵消。 */
    public static int totalDifference(List<StockCountLine> lines) {
        return lines.stream().mapToInt(line -> Math.abs(line.difference())).sum();
    }
}

package com.flowzati.archone.inventory.movement.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 到架上數完後送出的結果。
 *
 * @param countId 由畫面產生；重送時相同，只更正一次
 * @param shelfVersion 開始數之前畫面拿到的值；期間有人動過這一格就要重數
 */
public record CountStockCommand(
        UUID countId,
        UUID recountId,
        AccessibleOwners owners,
        UUID userId,
        String shelfVersion,
        List<Counted> counted,
        String note,
        Instant countedAt) {

    public CountStockCommand {
        counted = List.copyOf(counted);
        Set<LocalDate> expiryDates = new HashSet<>();
        for (Counted line : counted) {
            if (!expiryDates.add(line.expiryDate())) {
                throw new IllegalArgumentException("Each expiry date can be counted only once");
            }
        }
    }

    public record Counted(LocalDate expiryDate, int goodQuantity, int damagedQuantity) {}
}

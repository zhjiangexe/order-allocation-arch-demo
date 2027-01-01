package com.flowzati.archone.inventory.movement.application.result;

import com.flowzati.archone.inventory.movement.domain.valueobject.RecountReport;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockCount;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * 一筆複查。故意不含帳上的數量，避免數的人照著帳填；數完之後才在 {@code counts} 裡看得到。
 *
 * @param closedAt 還沒複查完為 {@code null}
 * @param expiryDates 帳上這一格有哪些效期；沒有效期的商品是一個 {@code null}
 * @param shelfVersion 架上的貨有人動過就會改變；送出數量時帶回來，過期就要重數
 * @param counts 由新到舊
 */
public record StockRecountView(
        UUID recountId,
        UUID ownerId,
        UUID locationId,
        String skuCode,
        Instant openedAt,
        Instant closedAt,
        List<LocalDate> expiryDates,
        String shelfVersion,
        List<RecountReport> reports,
        List<StockCount> counts) {}

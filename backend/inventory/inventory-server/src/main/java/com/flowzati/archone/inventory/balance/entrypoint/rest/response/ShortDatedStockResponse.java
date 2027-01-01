package com.flowzati.archone.inventory.balance.entrypoint.rest.response;

import com.flowzati.archone.inventory.balance.application.result.ShortDatedStockView;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * @param remainingDays 今天算起還剩幾天；已過期是負數
 * @param minRemainingDays 商品設定的出貨時至少剩幾天；{@code remainingDays} 比它小就是已經低於設定
 */
public record ShortDatedStockResponse(
        UUID stockQuantId,
        UUID facilityId,
        UUID locationId,
        String sku,
        LocalDate expiryDate,
        int remainingDays,
        int minRemainingDays,
        int onHandQuantity,
        int reservedQuantity) {

    public static ShortDatedStockResponse from(ShortDatedStockView stock, LocalDate today) {
        return new ShortDatedStockResponse(
                stock.stockQuantId(),
                stock.facilityId(),
                stock.locationId(),
                stock.skuCode(),
                stock.expiryDate(),
                Math.toIntExact(ChronoUnit.DAYS.between(today, stock.expiryDate())),
                stock.minRemainingDays(),
                stock.onHandQuantity(),
                stock.reservedQuantity());
    }
}

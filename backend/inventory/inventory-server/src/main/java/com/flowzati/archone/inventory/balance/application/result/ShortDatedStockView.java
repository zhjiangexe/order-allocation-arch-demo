package com.flowzati.archone.inventory.balance.application.result;

import java.time.LocalDate;
import java.util.UUID;

/**
 * 一批已經低於、或 7 天內會低於商品設定的貨。
 *
 * @param minRemainingDays 商品設定的出貨時至少剩幾天
 * @param reservedQuantity 已指定給訂單的數量
 */
public record ShortDatedStockView(
        UUID stockQuantId,
        UUID facilityId,
        UUID locationId,
        String skuCode,
        LocalDate expiryDate,
        int minRemainingDays,
        int onHandQuantity,
        int reservedQuantity) {}

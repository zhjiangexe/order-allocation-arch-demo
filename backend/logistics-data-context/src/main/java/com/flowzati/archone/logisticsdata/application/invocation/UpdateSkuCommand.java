package com.flowzati.archone.logisticsdata.application.invocation;

import java.util.UUID;

/** @param barcode 沒有條碼時為 {@code null}；原本有條碼的規格送 {@code null} 就是清除 */
public record UpdateSkuCommand(
        UUID ownerId,
        UUID userId,
        String productCode,
        String skuCode,
        String specName,
        int weightGram,
        String barcode,
        String reason) {}

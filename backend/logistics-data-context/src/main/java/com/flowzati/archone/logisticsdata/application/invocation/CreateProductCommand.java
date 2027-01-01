package com.flowzati.archone.logisticsdata.application.invocation;

import com.flowzati.archone.logisticsdata.domain.enums.TemperatureZoneType;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 新增一款商品；庫存與訂單都以規格為單位，因此至少要有一個規格。 */
public record CreateProductCommand(
        UUID ownerId,
        UUID userId,
        String productCode,
        String name,
        TemperatureZoneType temperatureZone,
        boolean hasExpiryDate,
        Integer recountDifferenceLimit,
        int minRemainingDays,
        List<NewSku> skus) {

    public CreateProductCommand {
        skus = List.copyOf(skus);
        if (skus.isEmpty()) {
            throw new IllegalArgumentException("A product requires at least one SKU");
        }
        Set<String> skuCodes = new HashSet<>();
        for (NewSku sku : skus) {
            if (!skuCodes.add(sku.skuCode())) {
                throw new IllegalArgumentException("SKU code is repeated: " + sku.skuCode());
            }
        }
    }
}

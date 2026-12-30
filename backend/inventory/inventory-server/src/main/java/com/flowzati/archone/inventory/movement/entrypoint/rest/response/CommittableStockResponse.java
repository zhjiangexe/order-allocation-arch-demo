package com.flowzati.archone.inventory.movement.entrypoint.rest.response;

import com.flowzati.archone.inventory.movement.application.result.CommittableStockView;

public record CommittableStockResponse(String sku, int reservedWithoutLocation, int committableQuantity) {

    public static CommittableStockResponse from(CommittableStockView view) {
        return new CommittableStockResponse(view.skuCode(), view.reservedWithoutLocation(), view.committableQuantity());
    }
}

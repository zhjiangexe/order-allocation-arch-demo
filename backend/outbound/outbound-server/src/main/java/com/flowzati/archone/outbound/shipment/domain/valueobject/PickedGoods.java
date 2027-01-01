package com.flowzati.archone.outbound.shipment.domain.valueobject;

import java.time.LocalDate;
import java.util.UUID;

/**
 * 出貨單取消時已經從儲位拿走的一筆貨。
 *
 * @param moveId 屬於哪一段庫存搬運
 * @param expiryDate 沒有效期的商品為 {@code null}
 */
public record PickedGoods(UUID pickTaskId, UUID moveId, UUID sourceLocationId, LocalDate expiryDate, int quantity) {

    public PickedGoods {
        if (pickTaskId == null || moveId == null || sourceLocationId == null || quantity <= 0) {
            throw new IllegalArgumentException(
                    "Picked goods require pick task, move, source location and a positive quantity");
        }
    }
}

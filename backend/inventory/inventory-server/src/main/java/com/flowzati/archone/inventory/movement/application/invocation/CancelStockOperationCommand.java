package com.flowzati.archone.inventory.movement.application.invocation;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * 倉庫已經停下一張取消的單。
 *
 * @param pickedGoods 已經從儲位拿走、要等放回的貨；一筆都沒拿時是空的
 */
public record CancelStockOperationCommand(UUID stockOperationId, List<PickedGoods> pickedGoods, Instant cancelledAt) {

    public CancelStockOperationCommand {
        if (stockOperationId == null || cancelledAt == null) {
            throw new IllegalArgumentException("Stock operation and cancellation time are required");
        }
        pickedGoods = List.copyOf(pickedGoods);
    }

    /** @param expiryDate 沒有效期的商品為 {@code null} */
    public record PickedGoods(
            UUID pickTaskId, UUID stockMoveId, UUID sourceLocationId, LocalDate expiryDate, int quantity) {

        public PickedGoods {
            if (pickTaskId == null || stockMoveId == null || sourceLocationId == null || quantity <= 0) {
                throw new IllegalArgumentException(
                        "Picked goods require pick task, stock move, source location and a positive quantity");
            }
        }
    }
}

package com.flowzati.archone.inventory.movement.domain.valueobject;

import java.util.UUID;

/**
 * 訂單取消時已經揀走、還沒完全放回儲位的庫存：放回之前繼續占住原本那一列，不能答應給別的訂單。
 *
 * @param pickTaskId 倉庫的哪一筆揀貨；同一筆可能橫跨好幾列庫存
 * @param unreturnedQuantity 找不到或放不回去的數量；不再占住，改由複查處理
 */
public record PutbackHold(
        UUID pickTaskId,
        UUID stockQuantId,
        UUID stockOperationId,
        int heldQuantity,
        int putBackQuantity,
        int unreturnedQuantity) {

    public PutbackHold {
        if (pickTaskId == null || stockQuantId == null || stockOperationId == null) {
            throw new IllegalArgumentException("Putback hold requires pick task, stock quant and stock operation");
        }
        if (heldQuantity <= 0
                || putBackQuantity < 0
                || unreturnedQuantity < 0
                || Math.addExact(putBackQuantity, unreturnedQuantity) > heldQuantity) {
            throw new IllegalArgumentException("Put-back and unreturned quantities must stay within the held quantity");
        }
    }

    public static PutbackHold of(UUID pickTaskId, UUID stockQuantId, UUID stockOperationId, int quantity) {
        return new PutbackHold(pickTaskId, stockQuantId, stockOperationId, quantity, 0, 0);
    }

    public int remaining() {
        return heldQuantity - putBackQuantity - unreturnedQuantity;
    }

    public PutbackHold putBack(int quantity) {
        requireRemaining(quantity);
        return new PutbackHold(
                pickTaskId,
                stockQuantId,
                stockOperationId,
                heldQuantity,
                putBackQuantity + quantity,
                unreturnedQuantity);
    }

    public PutbackHold leaveUnreturned(int quantity) {
        requireRemaining(quantity);
        return new PutbackHold(
                pickTaskId,
                stockQuantId,
                stockOperationId,
                heldQuantity,
                putBackQuantity,
                unreturnedQuantity + quantity);
    }

    private void requireRemaining(int quantity) {
        if (quantity <= 0 || quantity > remaining()) {
            throw new IllegalArgumentException("Only " + remaining() + " held units are still waiting for putback");
        }
    }
}

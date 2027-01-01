package com.flowzati.archone.inventory.movement.domain.valueobject;

import java.time.LocalDate;

/**
 * 一格裡一種效期數到幾件。
 *
 * @param expiryDate 沒有效期的商品為 {@code null}
 * @param shelfQuantity 帳上應該還在架上的數量；已揀走、還沒出貨的不算
 * @param goodQuantity 可以出的幾件
 * @param damagedQuantity 壞了的幾件；確認後從庫存扣掉
 */
public record StockCountLine(LocalDate expiryDate, int shelfQuantity, int goodQuantity, int damagedQuantity) {

    public StockCountLine {
        if (shelfQuantity < 0 || goodQuantity < 0 || damagedQuantity < 0) {
            throw new IllegalArgumentException("Counted quantities cannot be negative");
        }
    }

    /** 庫存要加或減幾件；正的是多出來。 */
    public int difference() {
        return goodQuantity - shelfQuantity;
    }
}

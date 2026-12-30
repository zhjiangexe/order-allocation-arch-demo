package com.flowzati.archone.inventory.movement.application.result;

/**
 * 一個商品在一座倉庫的承諾狀況。
 *
 * @param reservedWithoutLocation 已保留給訂單、還沒決定從哪個儲位拿的數量
 * @param committableQuantity 還能答應給訂單的數量；保留之後才過期時可能是負數
 */
public record CommittableStockView(String skuCode, int reservedWithoutLocation, int committableQuantity) {}

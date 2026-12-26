package com.flowzati.archone.contracts.inventory.v1;

/** Inventory events 寫入 Outbox 時使用的 stable aggregate type。 */
public final class InventoryAggregateTypes {

    /** 就是 StockQuant；值已寫在送出的訊息裡，改名會讓還沒處理完的訊息對不上。 */
    public static final String STOCK_POOL = "StockPool";

    public static final String STOCK_RECEIPT = "StockReceipt";
    public static final String STOCK_OPERATION = "StockOperation";

    private InventoryAggregateTypes() {}
}

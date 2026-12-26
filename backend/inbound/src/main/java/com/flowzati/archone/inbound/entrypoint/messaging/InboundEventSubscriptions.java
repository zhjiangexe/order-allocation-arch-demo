package com.flowzati.archone.inbound.entrypoint.messaging;

/** Inbound 的 Inbox 訂閱名稱。這些值寫進去重紀錄，永遠不能改。 */
public final class InboundEventSubscriptions {

    /** events 模式：inventory 回報庫存已增加。 */
    public static final String STOCK_RECEIPT_RESULTS = "inbound-stock-receipt-results";

    /**
     * temporal 模式：貨已上架 → 開始庫存更新流程。與 inventory movement 刻意共用：兩種模式互斥，由哪一方增加庫存，就由
     * 哪一方承接同一份訂閱。
     */
    public static final String WORKFLOW_PUTAWAYS = "inventory-putaways";

    private InboundEventSubscriptions() {}
}

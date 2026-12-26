package com.flowzati.archone.inbound.entrypoint.messaging;

/** Inbound 的 Inbox 訂閱名稱。這些值寫進去重紀錄，永遠不能改。 */
public final class InboundEventSubscriptions {

    /** events 模式：inventory 回報庫存已增加。 */
    public static final String STOCK_RECEIPT_RESULTS = "inbound-stock-receipt-results";

    private InboundEventSubscriptions() {}
}

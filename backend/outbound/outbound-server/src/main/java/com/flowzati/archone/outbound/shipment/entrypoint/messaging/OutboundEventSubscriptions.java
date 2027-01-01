package com.flowzati.archone.outbound.shipment.entrypoint.messaging;

/**
 * Outbound 的 Inbox 訂閱名稱。這些值寫進去重紀錄，永遠不能改。
 *
 * <p>前兩個名稱保留模組改名前的 {@code wms-} 開頭；改了會查不到舊的去重紀錄，把處理過的事件再做一次。
 */
public final class OutboundEventSubscriptions {

    public static final String FULFILLMENT_HANDOFF = "wms-fulfillment-handoff";
    public static final String ORDER_CANCELLATION_REQUESTS = "wms-order-cancellation-requests";
    public static final String PICK_SHORTAGES = "outbound-pick-shortages";

    private OutboundEventSubscriptions() {}
}

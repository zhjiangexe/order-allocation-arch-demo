package com.flowzati.archone.contracts.fulfillment.v1;

/** Fulfillment events 寫入 Outbox 時使用的 stable aggregate type。 */
public final class FulfillmentAggregateTypes {

    public static final String ORDER_CANCELLATION_REQUEST = "OrderCancellationRequest";

    private FulfillmentAggregateTypes() {}
}

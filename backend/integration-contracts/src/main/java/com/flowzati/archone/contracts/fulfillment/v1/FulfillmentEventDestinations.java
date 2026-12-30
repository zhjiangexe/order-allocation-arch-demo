package com.flowzati.archone.contracts.fulfillment.v1;

/** Fulfillment V1 integration events 的 stable logical destinations。 */
public final class FulfillmentEventDestinations {

    public static final String CANCELLATION_REQUESTS = "fulfillment.cancellation-requests";
    public static final String ORDERING_CANCELLATION_REQUESTS = "fulfillment.ordering-cancellation-requests";

    private FulfillmentEventDestinations() {}
}

package com.flowzati.archone.contracts.inbound.v1;

/** Inbound events 寫入 Outbox 時使用的 stable aggregate type。 */
public final class InboundAggregateTypes {

    public static final String PUTAWAY = "Putaway";

    private InboundAggregateTypes() {}
}

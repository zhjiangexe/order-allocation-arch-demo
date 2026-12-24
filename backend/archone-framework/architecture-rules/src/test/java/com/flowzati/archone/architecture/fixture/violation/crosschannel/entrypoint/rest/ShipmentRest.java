package com.flowzati.archone.architecture.fixture.violation.crosschannel.entrypoint.rest;

/** REST 入口直接呼叫 messaging 入口：各通道應各自轉成 Command 呼叫 Usecase。 */
public class ShipmentRest {
    private final com.flowzati.archone.architecture.fixture.violation.crosschannel.entrypoint.messaging
                    .ShipmentEventConsumer
            consumer;

    public ShipmentRest(
            com.flowzati.archone.architecture.fixture.violation.crosschannel.entrypoint.messaging.ShipmentEventConsumer
                    consumer) {
        this.consumer = consumer;
    }
}

package com.flowzati.archone.architecture.fixture.violation.publisherresult.application.port;

/** Publisher port 直接收 Usecase 的 Result，而不是 application.event 的 Application Event。 */
public interface ShipmentShippedPublisher {
    void publish(
            com.flowzati.archone.architecture.fixture.violation.publisherresult.application.result.ShipmentResult
                    result);
}

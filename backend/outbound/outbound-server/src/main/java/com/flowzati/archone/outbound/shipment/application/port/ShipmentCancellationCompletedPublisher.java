package com.flowzati.archone.outbound.shipment.application.port;

import com.flowzati.archone.outbound.shipment.application.event.ShipmentCancellationCompleted;

@FunctionalInterface
public interface ShipmentCancellationCompletedPublisher {

    void publish(ShipmentCancellationCompleted event);
}

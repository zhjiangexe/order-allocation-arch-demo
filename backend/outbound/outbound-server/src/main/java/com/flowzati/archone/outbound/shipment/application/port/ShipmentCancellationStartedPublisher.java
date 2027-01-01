package com.flowzati.archone.outbound.shipment.application.port;

import com.flowzati.archone.outbound.shipment.application.event.ShipmentCancellationStarted;

public interface ShipmentCancellationStartedPublisher {

    void publish(ShipmentCancellationStarted event);
}

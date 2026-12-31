package com.flowzati.archone.outbound.shipment.application.port;

import com.flowzati.archone.outbound.shipment.application.event.ShipmentUnreleased;

public interface ShipmentUnreleasedPublisher {

    void publish(ShipmentUnreleased event);
}

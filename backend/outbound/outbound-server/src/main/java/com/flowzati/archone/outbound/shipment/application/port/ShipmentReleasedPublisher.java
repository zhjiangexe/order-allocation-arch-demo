package com.flowzati.archone.outbound.shipment.application.port;

import com.flowzati.archone.outbound.shipment.application.event.ShipmentReleased;

public interface ShipmentReleasedPublisher {

    void publish(ShipmentReleased event);
}

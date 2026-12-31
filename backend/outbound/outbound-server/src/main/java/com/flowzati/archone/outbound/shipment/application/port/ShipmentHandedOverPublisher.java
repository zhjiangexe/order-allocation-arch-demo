package com.flowzati.archone.outbound.shipment.application.port;

import com.flowzati.archone.outbound.shipment.application.event.ShipmentHandedOver;

/** Publishes the completed outbound-to-carrier custody transfer. */
@FunctionalInterface
public interface ShipmentHandedOverPublisher {

    void publish(ShipmentHandedOver event);
}

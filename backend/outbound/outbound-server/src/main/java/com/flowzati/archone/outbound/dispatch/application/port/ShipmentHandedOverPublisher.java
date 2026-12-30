package com.flowzati.archone.outbound.dispatch.application.port;

import com.flowzati.archone.outbound.dispatch.application.event.ShipmentHandedOver;

/** Publishes the completed outbound-to-carrier custody transfer. */
@FunctionalInterface
public interface ShipmentHandedOverPublisher {

    void publish(ShipmentHandedOver event);
}

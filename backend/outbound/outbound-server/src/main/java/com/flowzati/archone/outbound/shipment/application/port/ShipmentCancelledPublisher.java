package com.flowzati.archone.outbound.shipment.application.port;

import com.flowzati.archone.outbound.shipment.application.event.ShipmentCancelled;

/** Publishes the completed Outbound Shipment cancellation fact. */
@FunctionalInterface
public interface ShipmentCancelledPublisher {

    void publish(ShipmentCancelled event);
}

package com.flowzati.archone.outbound.dispatch.application.port;

import com.flowzati.archone.outbound.dispatch.application.event.ShipmentDispatchStatusChanged;

@FunctionalInterface
public interface ShipmentDispatchStatusChangedPublisher {

    void publish(ShipmentDispatchStatusChanged event);
}

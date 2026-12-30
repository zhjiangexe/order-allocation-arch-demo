package com.flowzati.archone.outbound.picking.application.port;

import com.flowzati.archone.outbound.picking.application.event.PickingWorkStatusChanged;

@FunctionalInterface
public interface PickingWorkStatusChangedPublisher {

    void publish(PickingWorkStatusChanged event);
}

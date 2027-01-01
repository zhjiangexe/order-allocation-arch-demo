package com.flowzati.archone.inventory.allocation.application.port;

import com.flowzati.archone.inventory.allocation.application.event.PickShortageReassigned;

public interface PickShortageReassignedPublisher {
    void publish(PickShortageReassigned event);
}

package com.flowzati.archone.inventory.allocation.application.port;

import com.flowzati.archone.inventory.allocation.application.event.PickShortageWaiting;

public interface PickShortageWaitingPublisher {
    void publish(PickShortageWaiting event);
}

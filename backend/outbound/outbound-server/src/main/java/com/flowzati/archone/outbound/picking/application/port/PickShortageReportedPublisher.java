package com.flowzati.archone.outbound.picking.application.port;

import com.flowzati.archone.outbound.picking.application.event.PickShortageReported;

public interface PickShortageReportedPublisher {
    void publish(PickShortageReported event);
}

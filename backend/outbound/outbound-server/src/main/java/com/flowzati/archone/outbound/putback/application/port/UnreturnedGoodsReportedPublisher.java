package com.flowzati.archone.outbound.putback.application.port;

import com.flowzati.archone.outbound.putback.application.event.UnreturnedGoodsReported;

public interface UnreturnedGoodsReportedPublisher {

    void publish(UnreturnedGoodsReported event);
}

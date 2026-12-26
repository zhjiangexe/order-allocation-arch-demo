package com.flowzati.archone.inbound.application.port;

import com.flowzati.archone.inbound.application.event.PutawayConfirmed;

/** 在同一個交易內對外發布上架紀錄。 */
public interface PutawayConfirmedPublisher {

    void publish(PutawayConfirmed event);
}

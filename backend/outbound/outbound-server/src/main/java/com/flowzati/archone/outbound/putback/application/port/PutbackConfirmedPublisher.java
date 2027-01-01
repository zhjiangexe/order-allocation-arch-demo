package com.flowzati.archone.outbound.putback.application.port;

import com.flowzati.archone.outbound.putback.application.event.PutbackConfirmed;

public interface PutbackConfirmedPublisher {

    void publish(PutbackConfirmed event);
}

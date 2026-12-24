package com.flowzati.archone.architecture.fixture.violation.wallclock.infrastructure.messaging;

import java.time.Instant;

/** 發布時取系統時間，而不是事件本身的業務時間。 */
public class ShipmentShippedIntegrationEventAdapter {
    Instant occurredAt() {
        return Instant.now();
    }
}

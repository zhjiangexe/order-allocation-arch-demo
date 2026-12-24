package com.flowzati.archone.architecture.fixture.violation.randomid.infrastructure.persistence.jpa.model;

import java.util.UUID;

/** 自己產生隨機 UUID，而不是 IdGenerator 的 UUIDv7。 */
public class ShipmentLineEntity {
    private final UUID id = UUID.randomUUID();
}

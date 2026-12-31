package com.flowzati.archone.messaging.producer.common;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.api.MessageIdGenerator;
import java.util.UUID;

/** Default message identity generator: UUIDv7, so identities sort by the time they were generated. */
public final class TimeOrderedMessageIdGenerator implements MessageIdGenerator {

    @Override
    public UUID generate() {
        return IdGenerator.nextId();
    }
}

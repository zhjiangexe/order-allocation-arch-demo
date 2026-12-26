package com.flowzati.archone.inbound.domain.valueobject;

import com.flowzati.archone.inbound.domain.enums.ReceivingClosureType;

/** 不再等下一車的決定；只有人員事後結案時才有原因。 */
public record ReceivingClosure(ReceivingClosureType type, String reason, ActionStamp stamp) {

    public ReceivingClosure {
        if (type == null || stamp == null) {
            throw new IllegalArgumentException("Receiving closure requires a type and an action stamp");
        }
        if ((type == ReceivingClosureType.CLOSED_WITH_REASON) != (reason != null && !reason.isBlank())) {
            throw new IllegalArgumentException("Only closing with a reason records a reason, and it is required");
        }
    }
}

package com.flowzati.archone.inbound.domain.valueobject;

/** 必須說明原因的動作。 */
public record ReasonedAction(String reason, ActionStamp stamp) {

    public ReasonedAction {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Reason is required");
        }
        if (stamp == null) {
            throw new IllegalArgumentException("Action stamp is required");
        }
    }
}

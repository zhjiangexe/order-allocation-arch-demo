package com.flowzati.archone.inbound.entrypoint.rest.response;

import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import com.flowzati.archone.inbound.domain.valueobject.ReasonedAction;
import java.time.Instant;
import java.util.UUID;

/** @param reason 只有必須說明原因的動作才有值 */
public record ActionResponse(Instant at, UUID userId, String reason) {

    static ActionResponse from(ActionStamp stamp) {
        return stamp == null ? null : new ActionResponse(stamp.at(), stamp.userId(), null);
    }

    static ActionResponse from(ReasonedAction action) {
        return action == null
                ? null
                : new ActionResponse(action.stamp().at(), action.stamp().userId(), action.reason());
    }
}

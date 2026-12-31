package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.process.application.result.PickingWorkView;
import java.util.Optional;

/** @param work 現在要揀的工作；手上沒有、佇列也沒有可以揀的單時為 {@code null} */
public record CurrentPickingWorkResponse(PickingWorkResponse work) {

    public static CurrentPickingWorkResponse from(Optional<PickingWorkView> work) {
        return new CurrentPickingWorkResponse(
                work.map(PickingWorkResponse::from).orElse(null));
    }
}

package com.flowzati.archone.outbound.process.application.invocation;

import java.util.UUID;

/**
 * 這個人手上還沒揀完的工作。
 *
 * @param pickerId 沒有登入功能的部署是 {@code null}
 */
public record GetCurrentPickingWorkQuery(UUID facilityId, UUID pickerId) {

    public GetCurrentPickingWorkQuery {
        if (facilityId == null) {
            throw new IllegalArgumentException("Current picking work requires a facility");
        }
    }
}

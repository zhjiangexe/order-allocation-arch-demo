package com.flowzati.archone.outbound.loading.entrypoint.rest.response;

import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorDetails;
import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorRecord;
import java.time.Instant;
import java.util.UUID;

/**
 * 門口的一筆新增或修改紀錄。
 *
 * @param before 新增時為 {@code null}
 */
public record DockDoorRecordResponse(
        Instant at, UUID userId, DockDoorDetails before, DockDoorDetails after, String reason) {

    public static DockDoorRecordResponse from(DockDoorRecord dockDoorRecord) {
        return new DockDoorRecordResponse(
                dockDoorRecord.at(),
                dockDoorRecord.userId(),
                dockDoorRecord.before(),
                dockDoorRecord.after(),
                dockDoorRecord.reason());
    }
}

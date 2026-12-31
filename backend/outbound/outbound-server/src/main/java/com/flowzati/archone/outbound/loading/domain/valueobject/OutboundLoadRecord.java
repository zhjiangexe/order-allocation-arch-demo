package com.flowzati.archone.outbound.loading.domain.valueobject;

import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadRecordType;
import java.time.Instant;
import java.util.UUID;

/**
 * 班車上發生過的一件事，只新增、不修改。
 *
 * @param before 改之前的門口與時間；只有改班車時有
 * @param after 這件事之後的門口與時間
 * @param shipmentId 加入或移出的出貨單；其他動作為 {@code null}
 * @param reason 改班車、移出與取消一定要填
 * @param userId 操作的人；沒有登入功能的部署為 {@code null}
 */
public record OutboundLoadRecord(
        UUID loadId,
        OutboundLoadRecordType type,
        OutboundLoadDetails before,
        OutboundLoadDetails after,
        UUID shipmentId,
        String reason,
        Instant at,
        UUID userId) {

    public OutboundLoadRecord {
        if (loadId == null || type == null || after == null || at == null) {
            throw new IllegalArgumentException("Outbound load record requires a load, a type, its content and time");
        }
        if ((type == OutboundLoadRecordType.CHANGED) != (before != null)) {
            throw new IllegalArgumentException("Only a changed load records its previous content");
        }
        boolean aboutShipment =
                type == OutboundLoadRecordType.SHIPMENT_ADDED || type == OutboundLoadRecordType.SHIPMENT_REMOVED;
        if (aboutShipment != (shipmentId != null)) {
            throw new IllegalArgumentException("Only adding or removing a shipment records a shipment");
        }
        boolean reasonRequired = type == OutboundLoadRecordType.CHANGED
                || type == OutboundLoadRecordType.SHIPMENT_REMOVED
                || type == OutboundLoadRecordType.CANCELLED;
        if (reasonRequired && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException(
                    "A reason is required to change or cancel a load, or to remove its shipment");
        }
    }
}

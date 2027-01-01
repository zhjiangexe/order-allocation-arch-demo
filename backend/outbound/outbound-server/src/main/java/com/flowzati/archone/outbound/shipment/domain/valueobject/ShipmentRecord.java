package com.flowzati.archone.outbound.shipment.domain.valueobject;

import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import java.util.UUID;

/**
 * 出貨單上發生過的一件事，只新增、不修改。
 *
 * @param cancellationRequestId 由哪一次取消申請造成；與取消無關時為 {@code null}
 * @param userId 操作的人；系統做的為 {@code null}
 * @param reason 為什麼這樣做；收回、調到最前面、接手揀貨與同意照出一定要填；缺貨停下來時記的是已揀的貨放在哪裡；其他動作為
 *     {@code null}
 */
public record ShipmentRecord(
        UUID shipmentId, ShipmentRecordType type, UUID cancellationRequestId, UUID userId, String reason) {

    private static final int MAX_REASON_LENGTH = 512;

    public ShipmentRecord {
        if (shipmentId == null || type == null) {
            throw new IllegalArgumentException("Shipment record requires a shipment and a type");
        }
        boolean reasonRequired = type == ShipmentRecordType.UNRELEASED
                || type == ShipmentRecordType.EXPEDITED
                || type == ShipmentRecordType.PICKING_TAKEN_OVER
                || type == ShipmentRecordType.SHORT_DATED_ACCEPTED;
        if (reasonRequired && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException(
                    "A reason is required to unrelease or expedite a shipment, take over its picking,"
                            + " or accept short-dated goods");
        }
        if (reason != null && reason.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("Reason must not exceed " + MAX_REASON_LENGTH + " characters");
        }
    }

    /** 系統做的，沒有操作的人。 */
    public static ShipmentRecord of(UUID shipmentId, ShipmentRecordType type) {
        return new ShipmentRecord(shipmentId, type, null, null, null);
    }

    public static ShipmentRecord forCancellation(UUID shipmentId, ShipmentRecordType type, UUID requestId) {
        return new ShipmentRecord(shipmentId, type, requestId, null, null);
    }

    public static ShipmentRecord by(UUID shipmentId, ShipmentRecordType type, UUID userId) {
        return new ShipmentRecord(shipmentId, type, null, userId, null);
    }

    public static ShipmentRecord withReason(UUID shipmentId, ShipmentRecordType type, UUID userId, String reason) {
        return new ShipmentRecord(shipmentId, type, null, userId, reason.strip());
    }
}

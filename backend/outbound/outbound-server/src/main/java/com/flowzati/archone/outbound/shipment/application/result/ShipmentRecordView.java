package com.flowzati.archone.outbound.shipment.application.result;

import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import java.time.Instant;
import java.util.UUID;

/**
 * @param userId 操作的人；系統做的為 {@code null}
 * @param reason 收回或調到最前面的原因；其他動作為 {@code null}
 */
public record ShipmentRecordView(ShipmentRecordType type, Instant at, UUID userId, String reason) {}

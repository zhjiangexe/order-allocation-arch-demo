package com.flowzati.archone.outbound.loading.application.invocation;

import com.flowzati.archone.outbound.loading.domain.valueobject.OutboundLoadDetails;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import java.time.Instant;
import java.util.UUID;

/**
 * @param loadId 由畫面產生；同一個 ID 重送不會再開一班車
 * @param carrierId 交給物流商時是哪一家；其他方式為 {@code null}
 * @param userId 操作的人；沒有登入功能的部署為 {@code null}
 */
public record OpenOutboundLoadCommand(
        UUID loadId,
        UUID facilityId,
        DeliveryMethod deliveryMethod,
        UUID carrierId,
        OutboundLoadDetails details,
        UUID userId,
        Instant openedAt) {}

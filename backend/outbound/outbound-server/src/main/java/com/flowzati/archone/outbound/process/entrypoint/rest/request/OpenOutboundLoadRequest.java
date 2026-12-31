package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

/**
 * @param loadId 由畫面產生；同一個 ID 重送不會再開一班車
 * @param carrierId {@code deliveryMethod} 是 {@code CARRIER} 時必填，其他方式不能填
 */
public record OpenOutboundLoadRequest(
        @NotNull UUID loadId,
        @NotNull DeliveryMethod deliveryMethod,
        UUID carrierId,
        @NotNull UUID dockDoorId,
        @NotNull Instant plannedDepartureAt) {}

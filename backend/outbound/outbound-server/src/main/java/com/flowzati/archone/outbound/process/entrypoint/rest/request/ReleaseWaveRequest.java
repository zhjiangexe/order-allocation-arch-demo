package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * @param waveId 由畫面產生；同一個 ID 重送不會再放行一次
 * @param ownerId 選單時用的貨主條件，可以不填
 * @param dispatchByCutoff 選單時用的出貨期限條件，可以不填
 */
public record ReleaseWaveRequest(
        @NotNull UUID waveId,
        @NotNull UUID facilityId,
        UUID ownerId,
        Instant dispatchByCutoff,
        @NotEmpty @Size(max = 500) List<@NotNull UUID> shipmentIds) {}

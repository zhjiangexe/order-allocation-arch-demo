package com.flowzati.archone.outbound.api.shipment;

import java.time.Instant;
import java.util.UUID;

/** @param pickedBy 確認這一筆的人；系統確認、沒有登入功能的部署或還沒確認時為 {@code null} */
public record OutboundPickTaskView(
        UUID pickTaskId,
        UUID orderLineId,
        UUID moveId,
        String skuCode,
        UUID sourceLocationId,
        int requestedQuantity,
        int pickedQuantity,
        String status,
        Instant confirmedAt,
        UUID pickedBy) {}

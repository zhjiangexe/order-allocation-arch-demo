package com.flowzati.archone.fulfillment.application.invocation;

import java.time.Instant;
import java.util.UUID;

/** 保留的貨不夠了，整張訂單退回等待。 */
public record RecordStockReservationLostCommand(UUID stockOperationId, UUID orderId, Instant lostAt) {}

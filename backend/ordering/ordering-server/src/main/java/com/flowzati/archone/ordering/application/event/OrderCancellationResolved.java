package com.flowzati.archone.ordering.application.event;

import com.flowzati.archone.ordering.domain.enums.OrderCancellationOutcome;
import java.time.Instant;
import java.util.UUID;

/** 取消請求已有結果；{@code resolvedAt} 是取消完成（或判定）的業務時間，不是發布當下的系統時間。 */
public record OrderCancellationResolved(
        UUID requestId, UUID orderId, OrderCancellationOutcome status, Instant resolvedAt) {}

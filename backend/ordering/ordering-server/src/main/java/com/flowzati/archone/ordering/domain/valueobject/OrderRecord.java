package com.flowzati.archone.ordering.domain.valueobject;

import com.flowzati.archone.ordering.domain.enums.OrderRecordType;
import java.util.UUID;

/**
 * 訂單上發生過的一件事，只新增、不修改。
 *
 * @param cancellationRequestId 由哪一次取消申請造成；與取消無關時為 {@code null}
 * @param userId 操作的人；系統自動執行或沒有登入功能的部署為 {@code null}
 */
public record OrderRecord(UUID orderId, OrderRecordType type, UUID cancellationRequestId, UUID userId) {

    public OrderRecord {
        if (orderId == null || type == null) {
            throw new IllegalArgumentException("Order record requires an order and a type");
        }
    }

    public static OrderRecord placed(UUID orderId, UUID userId) {
        return new OrderRecord(orderId, OrderRecordType.PLACED, null, userId);
    }

    public static OrderRecord cancelled(UUID orderId, UUID cancellationRequestId) {
        return new OrderRecord(orderId, OrderRecordType.CANCELLED, cancellationRequestId, null);
    }

    public static OrderRecord cancellationRejected(UUID orderId, UUID cancellationRequestId) {
        return new OrderRecord(orderId, OrderRecordType.CANCELLATION_REJECTED, cancellationRequestId, null);
    }

    public static OrderRecord fulfilled(UUID orderId) {
        return new OrderRecord(orderId, OrderRecordType.FULFILLED, null, null);
    }
}

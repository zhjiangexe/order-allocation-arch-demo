package com.flowzati.archone.inbound.domain.valueobject;

import com.flowzati.archone.inbound.domain.enums.InboundRecordType;
import java.util.List;
import java.util.UUID;

/**
 * 入庫單上發生過的一件事，只新增、不修改。
 *
 * <p>{@code changes} 只記之後可能再改變的內容；上架的商品、數量與儲位不會再變，由 {@code putawayId} 查得。
 *
 * @param arrivalId 與某一車有關時才有值
 * @param putawayId 與某一次上架有關時才有值
 * @param reason 只有必須說明原因的動作才有值
 */
public record InboundOrderRecord(
        InboundRecordType type,
        UUID arrivalId,
        UUID putawayId,
        List<RecordedChange> changes,
        String reason,
        ActionStamp stamp) {

    public InboundOrderRecord {
        if (type == null || stamp == null) {
            throw new IllegalArgumentException("Inbound order record requires a type and an action stamp");
        }
        changes = List.copyOf(changes);
    }
}

package com.flowzati.archone.fulfillment.application.state;

import com.flowzati.archone.fulfillment.application.enums.CancellationRecordType;
import com.flowzati.archone.fulfillment.application.invocation.FulfillmentCancellationCommand;
import java.util.UUID;

/**
 * 一次取消申請上發生過的事，只新增、不修改。
 *
 * @param reason 申請的原因；被拒絕時為 {@code null}
 * @param userId 申請的人；拒絕由系統判斷，沒有登入功能的部署也沒有申請的人，都為 {@code null}
 */
public record CancellationRecord(
        UUID orderId, UUID cancellationRequestId, CancellationRecordType type, String reason, UUID userId) {

    public static CancellationRecord requested(FulfillmentCancellationCommand command) {
        return new CancellationRecord(
                command.orderId(),
                command.requestId(),
                CancellationRecordType.REQUESTED,
                command.reason(),
                command.userId());
    }

    public static CancellationRecord rejected(UUID orderId, UUID cancellationRequestId) {
        return new CancellationRecord(orderId, cancellationRequestId, CancellationRecordType.REJECTED, null, null);
    }
}

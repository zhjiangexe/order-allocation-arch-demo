package com.flowzati.archone.outbound.putback.domain.valueobject;

import com.flowzati.archone.outbound.putback.domain.enums.PutbackRecordType;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 放回過程中的一個動作，只新增、不修改。
 *
 * @param id 由畫面產生；重送時認得出是同一筆
 * @param locationId 放回哪一個儲位；其他動作為 {@code null}
 * @param reason 找到的比揀走的少、或放不回去的原因；其他動作為 {@code null}
 * @param unscannableReason 掃不了改用手動確認的原因；有掃描時為 {@code null}
 * @param userId 操作的人；系統模擬或沒有登入功能的部署為 {@code null}
 */
public record PutbackRecord(
        UUID id,
        UUID pickTaskId,
        PutbackRecordType type,
        int quantity,
        UUID locationId,
        String reason,
        String unscannableReason,
        Instant recordedAt,
        UUID userId) {

    private static final int MAX_REASON_LENGTH = 512;

    public PutbackRecord {
        if (id == null || pickTaskId == null || type == null || recordedAt == null) {
            throw new IllegalArgumentException("Putback record requires an ID, a pick task, a type and a time");
        }
        if (quantity < 0 || (quantity == 0 && type != PutbackRecordType.FOUND)) {
            throw new IllegalArgumentException("Putback record quantity must be positive");
        }
        if ((type == PutbackRecordType.PUT_BACK) != (locationId != null)) {
            throw new IllegalArgumentException("Only goods put back have a location");
        }
        reason = normalized(reason);
        unscannableReason = normalized(unscannableReason);
    }

    /** 重送時內容是否相同；時間與操作的人不算。 */
    public boolean hasSameContent(PutbackRecord other) {
        return pickTaskId.equals(other.pickTaskId)
                && type == other.type
                && quantity == other.quantity
                && Objects.equals(locationId, other.locationId)
                && Objects.equals(reason, other.reason)
                && Objects.equals(unscannableReason, other.unscannableReason);
    }

    private static String normalized(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        if (text.strip().length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("Reason must not exceed " + MAX_REASON_LENGTH + " characters");
        }
        return text.strip();
    }
}

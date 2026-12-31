package com.flowzati.archone.outbound.packing.domain.valueobject;

import com.flowzati.archone.outbound.packing.domain.enums.CartonRecordType;
import java.util.UUID;

/**
 * 箱子上發生過的一件事，只新增、不修改。
 *
 * @param trackingNoBefore 改之前的物流單號；只有改物流單號或重量時有意義
 * @param weightGramsBefore 改之前的重量；只有改物流單號或重量時有意義
 * @param trackingNo 這件事之後的物流單號
 * @param weightGrams 這件事之後的重量
 * @param userId 操作的人；系統做的為 {@code null}
 * @param reason 為什麼這樣做；移除一定要填
 */
public record CartonRecord(
        UUID cartonId,
        CartonRecordType type,
        String trackingNoBefore,
        Integer weightGramsBefore,
        String trackingNo,
        Integer weightGrams,
        UUID userId,
        String reason) {

    private static final int MAX_REASON_LENGTH = 512;

    public CartonRecord {
        if (cartonId == null || type == null) {
            throw new IllegalArgumentException("Carton record requires a carton and a type");
        }
        if (type == CartonRecordType.REMOVED && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A reason is required to remove a carton");
        }
        if (reason != null && reason.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("Reason must not exceed " + MAX_REASON_LENGTH + " characters");
        }
    }
}

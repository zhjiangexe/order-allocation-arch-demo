package com.flowzati.archone.inventory.movement.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

/**
 * 更正儲位與效期共同需要的內容。
 *
 * @param correctionId 呼叫端產生；重送時相同，只會更正一次
 * @param userId 操作的人；沒有登入功能的部署為 {@code null}
 */
public record StockCorrectionDetails(
        UUID correctionId, UUID stockQuantId, AccessibleOwners owners, UUID userId, String reason) {

    public StockCorrectionDetails {
        if (correctionId == null || stockQuantId == null || owners == null) {
            throw new IllegalArgumentException("Correction ID, stock quant ID and accessible owners are required");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A stock correction requires a reason");
        }
    }
}

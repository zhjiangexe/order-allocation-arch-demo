package com.flowzati.archone.outbound.picking.domain.valueobject;

import com.flowzati.archone.outbound.picking.domain.enums.PickShortageReason;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * 一筆揀貨的確認內容：誰確認的、掃到什麼、拿了多少。
 *
 * @param pickedBy 確認的人；系統或沒有登入功能的部署為 {@code null}
 * @param scannedLocationId 掃到的儲位；掃不了改用手動確認時可以是 {@code null}
 * @param scannedSkuCode 掃到的商品；掃不了改用手動確認時可以是 {@code null}
 * @param expiryConfirmed 是否確認過拿的是 {@code confirmedExpiryDate} 這個效期
 * @param confirmedExpiryDate 確認拿的效期；沒有效期的貨為 {@code null}
 * @param unscannableReason 掃不了的原因；有掃描時為 {@code null}
 * @param shortageReason 拿到的比要拿的少時，是找不到還是壞了；數量足夠時為 {@code null}
 */
public record PickConfirmation(
        UUID pickedBy,
        UUID scannedLocationId,
        String scannedSkuCode,
        int quantity,
        boolean expiryConfirmed,
        LocalDate confirmedExpiryDate,
        String unscannableReason,
        PickShortageReason shortageReason,
        Instant confirmedAt) {
    private static final int MAX_REASON_LENGTH = 512;

    public PickConfirmation {
        if (confirmedAt == null) {
            throw new IllegalArgumentException("Pick confirmation time is required");
        }
        if (unscannableReason != null) {
            unscannableReason = unscannableReason.strip();
            if (unscannableReason.isEmpty() || unscannableReason.length() > MAX_REASON_LENGTH) {
                throw new IllegalArgumentException(
                        "The reason a pick cannot be scanned must be 1 to " + MAX_REASON_LENGTH + " characters");
            }
        }
    }

    /** 掃不了、改用手動確認。 */
    public boolean manual() {
        return unscannableReason != null;
    }
}

package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.outbound.picking.domain.enums.PickShortageReason;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * 人員在揀貨畫面確認一筆揀貨。
 *
 * @param pickedBy 確認的人；沒有登入功能的部署是 {@code null}
 * @param scannedLocationId 掃到的儲位；掃不了改用手動確認時可以是 {@code null}
 * @param scannedSkuCode 掃到的商品；掃不了改用手動確認時可以是 {@code null}
 * @param expiryConfirmed 是否確認過拿的是 {@code confirmedExpiryDate} 這個效期
 * @param unscannableReason 掃不了的原因；有掃描時為 {@code null}
 * @param shortageReason 拿到的比要拿的少時，是找不到還是壞了；數量足夠時為 {@code null}
 */
public record ConfirmScannedPickCommand(
        UUID pickTaskId,
        AccessibleOwners owners,
        UUID pickedBy,
        UUID scannedLocationId,
        String scannedSkuCode,
        int quantity,
        boolean expiryConfirmed,
        LocalDate confirmedExpiryDate,
        String unscannableReason,
        PickShortageReason shortageReason,
        Instant confirmedAt) {

    public ConfirmScannedPickCommand {
        if (pickTaskId == null || owners == null || confirmedAt == null) {
            throw new IllegalArgumentException(
                    "Pick confirmation requires a pick task, the caller's owners and a time");
        }
    }
}

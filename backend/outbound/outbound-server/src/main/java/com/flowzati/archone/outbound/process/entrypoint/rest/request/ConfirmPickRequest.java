package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import com.flowzati.archone.outbound.picking.domain.enums.PickShortageReason;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/**
 * @param scannedLocationId 掃到的儲位；掃不了改用手動確認時可以不填
 * @param scannedSkuCode 掃到的商品；掃不了改用手動確認時可以不填
 * @param expiryConfirmed 是否確認過拿的是 {@code confirmedExpiryDate} 這個效期；這個儲位同一個商品有好幾種效期時必須為 true，不填當作 false
 * @param unscannableReason 掃不了的原因；有掃描時不填
 * @param shortageReason 拿到的比要拿的少時，是找不到（NOT_FOUND）還是壞了（DAMAGED）；數量足夠時不填
 */
public record ConfirmPickRequest(
        UUID scannedLocationId,
        @Size(max = 64) String scannedSkuCode,
        @NotNull @Min(0) Integer quantity,
        Boolean expiryConfirmed,
        LocalDate confirmedExpiryDate,
        @Size(max = 512) String unscannableReason,
        PickShortageReason shortageReason) {}

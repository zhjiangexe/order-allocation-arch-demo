package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * 貨主同意照出不夠新鮮的貨。
 *
 * @param batches 貨主在畫面上看到的那幾批；之後才變得不夠新鮮的不算同意
 * @param userId 操作的人；沒有登入功能的部署是 {@code null}
 */
public record AcceptShortDatedGoodsCommand(
        UUID shipmentId, Set<Batch> batches, AccessibleOwners owners, UUID userId, String reason, Instant acceptedAt) {

    public AcceptShortDatedGoodsCommand {
        if (shipmentId == null || owners == null || acceptedAt == null) {
            throw new IllegalArgumentException("A shipment, the caller's owners and a time are required");
        }
        if (batches == null || batches.isEmpty()) {
            throw new IllegalArgumentException("At least one batch is required");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required to accept short-dated goods");
        }
        batches = Set.copyOf(batches);
    }

    /** 一種商品的一個效期。 */
    public record Batch(String skuCode, LocalDate expiryDate) {

        public Batch {
            if (skuCode == null || skuCode.isBlank() || expiryDate == null) {
                throw new IllegalArgumentException("A batch requires a SKU and an expiry date");
            }
        }
    }
}

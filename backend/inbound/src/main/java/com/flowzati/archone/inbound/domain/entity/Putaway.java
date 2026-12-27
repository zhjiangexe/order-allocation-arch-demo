package com.flowzati.archone.inbound.domain.entity;

import com.flowzati.archone.inbound.domain.enums.PutawayStatus;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * 同一個商品、儲位、入庫日與效期的一次上架；{@code id} 也用來避免重複增加庫存。
 *
 * @param expiryDate 沒有效期的商品是 {@code null}
 * @param stockUpdateStartedAt 從何時開始等庫存增加；人員要求重試時重新起算
 */
public record Putaway(
        UUID id,
        String skuCode,
        UUID locationId,
        LocalDate inDate,
        LocalDate expiryDate,
        int quantity,
        PutawayStatus status,
        ActionStamp putAway,
        Instant stockUpdateStartedAt) {

    public Putaway {
        if (id == null || locationId == null || status == null || putAway == null || stockUpdateStartedAt == null) {
            throw new IllegalArgumentException(
                    "Putaway requires an ID, a location, a status, an action stamp and a stock update start");
        }
        if (skuCode == null || skuCode.isBlank()) {
            throw new IllegalArgumentException("Putaway SKU is required");
        }
        if (inDate == null) {
            throw new IllegalArgumentException("Putaway in-date is required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Putaway quantity must be positive");
        }
    }

    public static Putaway confirmed(
            UUID id,
            String skuCode,
            UUID locationId,
            LocalDate inDate,
            LocalDate expiryDate,
            int quantity,
            ActionStamp putAway) {
        return new Putaway(
                id,
                skuCode,
                locationId,
                inDate,
                expiryDate,
                quantity,
                PutawayStatus.STOCK_UPDATING,
                putAway,
                putAway.at());
    }

    Putaway stocked() {
        return withStockUpdate(PutawayStatus.STOCKED, stockUpdateStartedAt);
    }

    Putaway needingAttention() {
        return withStockUpdate(PutawayStatus.NEEDS_ATTENTION, stockUpdateStartedAt);
    }

    Putaway stockUpdateRestarted(Instant at) {
        return withStockUpdate(PutawayStatus.STOCK_UPDATING, at);
    }

    private Putaway withStockUpdate(PutawayStatus newStatus, Instant startedAt) {
        return new Putaway(id, skuCode, locationId, inDate, expiryDate, quantity, newStatus, putAway, startedAt);
    }

    /** 同一次上架重送時內容必須相同；操作時間與人員不列入比較。 */
    boolean hasSameContent(Putaway other) {
        return skuCode.equals(other.skuCode)
                && locationId.equals(other.locationId)
                && inDate.equals(other.inDate)
                && Objects.equals(expiryDate, other.expiryDate)
                && quantity == other.quantity;
    }
}

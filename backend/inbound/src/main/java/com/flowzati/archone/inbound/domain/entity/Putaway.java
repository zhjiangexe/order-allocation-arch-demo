package com.flowzati.archone.inbound.domain.entity;

import com.flowzati.archone.inbound.domain.enums.PutawayStatus;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import java.time.LocalDate;
import java.util.UUID;

/** 同一個商品、儲位、入庫日與效期的一次上架；{@code id} 也用來避免重複增加庫存。 */
public record Putaway(
        UUID id,
        String skuCode,
        UUID locationId,
        LocalDate inDate,
        LocalDate expiryDate,
        int quantity,
        PutawayStatus status,
        ActionStamp putAway) {

    public Putaway {
        if (id == null || locationId == null || status == null || putAway == null) {
            throw new IllegalArgumentException("Putaway requires an ID, a location, a status and an action stamp");
        }
        if (skuCode == null || skuCode.isBlank()) {
            throw new IllegalArgumentException("Putaway SKU is required");
        }
        if (inDate == null || expiryDate == null) {
            throw new IllegalArgumentException("Putaway dates are required");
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
                id, skuCode, locationId, inDate, expiryDate, quantity, PutawayStatus.STOCK_UPDATING, putAway);
    }

    Putaway stocked() {
        return new Putaway(id, skuCode, locationId, inDate, expiryDate, quantity, PutawayStatus.STOCKED, putAway);
    }

    /** 同一次上架重送時內容必須相同；操作時間與人員不列入比較。 */
    boolean hasSameContent(Putaway other) {
        return skuCode.equals(other.skuCode)
                && locationId.equals(other.locationId)
                && inDate.equals(other.inDate)
                && expiryDate.equals(other.expiryDate)
                && quantity == other.quantity;
    }
}

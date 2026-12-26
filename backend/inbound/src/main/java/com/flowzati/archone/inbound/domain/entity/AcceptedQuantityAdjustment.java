package com.flowzati.archone.inbound.domain.entity;

import com.flowzati.archone.inbound.domain.valueobject.ReasonedAction;
import java.util.UUID;

/** 驗收後調整良品數量的紀錄。 */
public record AcceptedQuantityAdjustment(
        UUID id, String skuCode, int quantityBefore, int quantityAfter, ReasonedAction action) {

    public AcceptedQuantityAdjustment {
        if (id == null || skuCode == null || action == null) {
            throw new IllegalArgumentException("Accepted quantity adjustment is incomplete");
        }
        if (quantityBefore < 0 || quantityAfter < 0 || quantityBefore == quantityAfter) {
            throw new IllegalArgumentException("Accepted quantity adjustment must change the quantity");
        }
    }
}

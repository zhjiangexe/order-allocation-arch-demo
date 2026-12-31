package com.flowzati.archone.outbound.process.application.invocation;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Inventory 已決定這張單從哪些儲位拿貨。
 *
 * @param waveId 這份結果是為哪一次放行決定的；出貨單已收回或改由另一波放行時，這份結果已經過期。升級前送出的事件沒有這一項
 */
public record CreatePickingWorkCommand(UUID stockOperationId, UUID waveId, List<Pick> picks) {

    public CreatePickingWorkCommand {
        if (stockOperationId == null || picks == null || picks.isEmpty()) {
            throw new IllegalArgumentException("Picking work requires a stock operation and picks");
        }
        picks = List.copyOf(picks);
        Set<List<UUID>> locations = new HashSet<>();
        if (picks.stream().anyMatch(pick -> !locations.add(List.of(pick.moveId(), pick.locationId())))) {
            throw new IllegalArgumentException("Picking work requires one pick per move and location");
        }
    }

    /** 一筆 move 在一個儲位要拿的數量；分散在多個儲位時各一筆。 */
    public record Pick(UUID orderLineId, UUID moveId, String skuCode, UUID locationId, int quantity) {

        public Pick {
            if (orderLineId == null || moveId == null || locationId == null) {
                throw new IllegalArgumentException("Pick requires order line, move and location IDs");
            }
            if (skuCode == null || skuCode.isBlank() || quantity <= 0) {
                throw new IllegalArgumentException("Pick requires SKU and positive quantity");
            }
        }
    }
}

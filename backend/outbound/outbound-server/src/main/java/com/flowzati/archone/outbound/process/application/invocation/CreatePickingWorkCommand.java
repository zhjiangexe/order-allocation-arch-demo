package com.flowzati.archone.outbound.process.application.invocation;

import java.time.LocalDate;
import java.util.Arrays;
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
        Set<List<Object>> picked = new HashSet<>();
        if (picks.stream()
                .anyMatch(pick -> !picked.add(Arrays.asList(pick.moveId(), pick.locationId(), pick.expiryDate())))) {
            throw new IllegalArgumentException("Picking work requires one pick per move, location and expiry date");
        }
    }

    /**
     * 一筆 move 在一個儲位要拿的一種效期與數量；分散在多個儲位或多個效期時各一筆。
     *
     * @param expiryDate 沒有效期的商品為 {@code null}
     * @param mixedExpiry 這個儲位同一個商品還有別的效期，拿的時候要確認效期
     */
    public record Pick(
            UUID orderLineId,
            UUID moveId,
            String skuCode,
            UUID locationId,
            int quantity,
            LocalDate expiryDate,
            boolean mixedExpiry) {

        public Pick {
            if (orderLineId == null || moveId == null || locationId == null) {
                throw new IllegalArgumentException("Pick requires order line, move and location IDs");
            }
            if (skuCode == null || skuCode.isBlank() || quantity <= 0) {
                throw new IllegalArgumentException("Pick requires SKU and positive quantity");
            }
        }

        /** 沒有效期的一筆。 */
        public Pick(UUID orderLineId, UUID moveId, String skuCode, UUID locationId, int quantity) {
            this(orderLineId, moveId, skuCode, locationId, quantity, null, false);
        }
    }
}

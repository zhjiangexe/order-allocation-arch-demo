package com.flowzati.archone.inventory.allocation.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.inventory.allocation.application.state.ReservationQueueKey;
import com.flowzati.archone.inventory.allocation.application.store.StockReservationBacklogStore;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Focused bounded anti-entropy discovery isolated from aggregate persistence. */
@Repository
public class StockReservationBacklogStoreAdapter implements StockReservationBacklogStore {

    private final JdbcClient jdbcClient;

    public StockReservationBacklogStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public List<ReservationQueueKey> findQueueKeysWithAvailableStock(
            LocalDate today, int limit, ReservationQueueKey after) {
        if (today == null || limit <= 0) {
            throw new IllegalArgumentException("Pending operation queue date and positive limit are required");
        }
        String cursorCondition = after == null
                ? ""
                : "AND (waiting.owner_id, waiting.facility_id, waiting.sku_code) > (:afterOwner, :afterFacility, :afterSku)";
        var query = jdbcClient
                .sql("""
                WITH waiting AS (
                    SELECT DISTINCT operation.owner_id, operation_type.facility_id, move.sku_code
                      FROM stock_operations operation
                      JOIN stock_operation_types operation_type
                        ON operation_type.id = operation.stock_operation_type_id
                      JOIN stock_moves move ON move.stock_operation_id = operation.id
                     WHERE operation.state = 'CONFIRMED'
                       AND operation.direction = 'OUTBOUND'
                       AND move.state = 'CONFIRMED'
                    UNION
                    -- 揀到一半缺貨的單也在等同一個商品。
                    SELECT move.owner_id, location.facility_id, move.sku_code
                      FROM stock_pick_shortages shortage
                      JOIN stock_moves move ON move.id = shortage.move_id
                      JOIN stock_locations location ON location.id = shortage.location_id
                     WHERE shortage.status = 'WAITING'
                ), reserved AS (
                    -- 已答應給別張單、還沒指定儲位的數量，不能再拿來喚醒等待的單。
                    SELECT move.owner_id, operation_type.facility_id, move.sku_code,
                           SUM(move.demand_quantity) AS quantity
                      FROM stock_moves move
                      JOIN stock_operations operation ON operation.id = move.stock_operation_id
                      JOIN stock_operation_types operation_type
                        ON operation_type.id = operation.stock_operation_type_id
                     WHERE move.state = 'RESERVED'
                     GROUP BY move.owner_id, operation_type.facility_id, move.sku_code
                )
                SELECT waiting.owner_id, waiting.facility_id, waiting.sku_code
                  FROM waiting
                  LEFT JOIN reserved USING (owner_id, facility_id, sku_code)
                 WHERE (SELECT COALESCE(SUM(quant.on_hand_quantity - quant.reserved_quantity), 0)
                          FROM allocatable_stock_quants quant
                         WHERE quant.owner_id = waiting.owner_id
                           AND quant.facility_id = waiting.facility_id
                           AND quant.sku_code = waiting.sku_code
                           AND (quant.expiry_date IS NULL OR quant.expiry_date >= :today))
                       > COALESCE(reserved.quantity, 0)
                 %s
                 ORDER BY waiting.owner_id, waiting.facility_id, waiting.sku_code
                 LIMIT :limit
                """.formatted(cursorCondition))
                .param("today", today)
                .param("limit", limit);
        if (after != null) {
            query.param("afterOwner", after.ownerId())
                    .param("afterFacility", after.facilityId())
                    .param("afterSku", after.skuCode());
        }
        return query.query((row, ignored) -> new ReservationQueueKey(
                        row.getObject("owner_id", java.util.UUID.class),
                        row.getObject("facility_id", java.util.UUID.class),
                        row.getString("sku_code")))
                .list();
    }
}

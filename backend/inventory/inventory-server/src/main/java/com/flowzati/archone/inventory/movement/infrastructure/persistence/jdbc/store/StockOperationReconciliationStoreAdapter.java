package com.flowzati.archone.inventory.movement.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.inventory.movement.application.result.StockOperationReconciliationReport;
import com.flowzati.archone.inventory.movement.application.store.StockOperationReconciliationStore;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** PostgreSQL projection of invariants also protected by deferred database constraints. */
@Repository
public class StockOperationReconciliationStoreAdapter implements StockOperationReconciliationStore {

    private final JdbcClient jdbcClient;

    public StockOperationReconciliationStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public StockOperationReconciliationReport inspect(int sampleLimit) {
        if (sampleLimit <= 0) {
            throw new IllegalArgumentException("Stock operation reconciliation sample limit must be positive");
        }
        return new StockOperationReconciliationReport(
                heterogeneousOperationIds(sampleLimit),
                moveLineCoverageMismatchMoveIds(sampleLimit),
                reservedCounterMismatchStockQuantIds(sampleLimit));
    }

    private List<UUID> heterogeneousOperationIds(int sampleLimit) {
        return jdbcClient.sql("""
                SELECT operation.id
                  FROM stock_operations operation
                 WHERE NOT EXISTS (
                           SELECT 1
                             FROM stock_moves move
                            WHERE move.stock_operation_id = operation.id)
                    OR EXISTS (
                           SELECT 1
                             FROM stock_moves move
                            WHERE move.stock_operation_id = operation.id
                              AND move.state <> operation.state)
                 ORDER BY operation.id
                 LIMIT ?
                """).param(sampleLimit).query(UUID.class).list();
    }

    private List<UUID> moveLineCoverageMismatchMoveIds(int sampleLimit) {
        return jdbcClient.sql("""
                SELECT move.id
                  FROM stock_moves move
                  LEFT JOIN stock_move_lines move_line ON move_line.move_id = move.id
                 GROUP BY move.id, move.state, move.demand_quantity
                HAVING (move.state IN ('CONFIRMED', 'RESERVED', 'CANCELLED') AND COUNT(move_line.id) <> 0)
                    OR (move.state IN ('ASSIGNED', 'DONE')
                        AND COALESCE(SUM(move_line.quantity), 0) + COALESCE((
                                SELECT SUM(shortage.quantity)
                                  FROM stock_pick_shortages shortage
                                 WHERE shortage.move_id = move.id
                                   AND shortage.status = 'WAITING'), 0) <> move.demand_quantity)
                 ORDER BY move.id
                 LIMIT ?
                """).param(sampleLimit).query(UUID.class).list();
    }

    private List<UUID> reservedCounterMismatchStockQuantIds(int sampleLimit) {
        return jdbcClient.sql("""
                SELECT stock_quant.id
                  FROM stock_quants stock_quant
                 WHERE stock_quant.reserved_quantity <> COALESCE((
                       SELECT SUM(move_line.quantity)
                         FROM stock_move_lines move_line
                         JOIN stock_moves move ON move.id = move_line.move_id
                        WHERE move_line.stock_quant_id = stock_quant.id
                          AND move.state = 'ASSIGNED'
                   ), 0)
                   + COALESCE((
                       SELECT SUM(hold.held_quantity - hold.put_back_quantity - hold.unreturned_quantity)
                         FROM stock_putback_holds hold
                        WHERE hold.stock_quant_id = stock_quant.id
                   ), 0)
                 ORDER BY stock_quant.id
                 LIMIT ?
                """).param(sampleLimit).query(UUID.class).list();
    }
}

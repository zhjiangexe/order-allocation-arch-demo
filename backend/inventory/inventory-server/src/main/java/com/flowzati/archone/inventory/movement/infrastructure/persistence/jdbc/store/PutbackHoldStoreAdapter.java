package com.flowzati.archone.inventory.movement.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.inventory.movement.application.store.PutbackHoldStore;
import com.flowzati.archone.inventory.movement.domain.valueobject.PutbackHold;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PutbackHoldStoreAdapter implements PutbackHoldStore {

    private static final String INSERT = """
      INSERT INTO stock_putback_holds
             (pick_task_id, stock_quant_id, stock_operation_id, held_quantity, put_back_quantity,
              unreturned_quantity, held_at)
      VALUES (:pickTaskId, :stockQuantId, :stockOperationId, :heldQuantity, :putBackQuantity,
              :unreturnedQuantity, CURRENT_TIMESTAMP)
      """;

    private static final String LOCK_BY_PICK_TASK = """
      SELECT hold.pick_task_id, hold.stock_quant_id, hold.stock_operation_id, hold.held_quantity,
             hold.put_back_quantity, hold.unreturned_quantity
        FROM stock_putback_holds hold
        JOIN stock_quants quant ON quant.id = hold.stock_quant_id
       WHERE hold.pick_task_id = :pickTaskId
       ORDER BY quant.in_date, quant.id
         FOR UPDATE OF hold
      """;

    private static final String UPDATE = """
      UPDATE stock_putback_holds
         SET put_back_quantity = :putBackQuantity,
             unreturned_quantity = :unreturnedQuantity
       WHERE pick_task_id = :pickTaskId
         AND stock_quant_id = :stockQuantId
      """;

    private final JdbcClient jdbcClient;

    public PutbackHoldStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void saveAll(List<PutbackHold> holds) {
        for (PutbackHold hold : holds) {
            jdbcClient
                    .sql(INSERT)
                    .param("pickTaskId", hold.pickTaskId())
                    .param("stockQuantId", hold.stockQuantId())
                    .param("stockOperationId", hold.stockOperationId())
                    .param("heldQuantity", hold.heldQuantity())
                    .param("putBackQuantity", hold.putBackQuantity())
                    .param("unreturnedQuantity", hold.unreturnedQuantity())
                    .update();
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<PutbackHold> lockByPickTaskId(UUID pickTaskId) {
        return jdbcClient
                .sql(LOCK_BY_PICK_TASK)
                .param("pickTaskId", pickTaskId)
                .query((row, ignored) -> new PutbackHold(
                        row.getObject("pick_task_id", UUID.class),
                        row.getObject("stock_quant_id", UUID.class),
                        row.getObject("stock_operation_id", UUID.class),
                        row.getInt("held_quantity"),
                        row.getInt("put_back_quantity"),
                        row.getInt("unreturned_quantity")))
                .list();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void updateProgress(PutbackHold hold) {
        jdbcClient
                .sql(UPDATE)
                .param("pickTaskId", hold.pickTaskId())
                .param("stockQuantId", hold.stockQuantId())
                .param("putBackQuantity", hold.putBackQuantity())
                .param("unreturnedQuantity", hold.unreturnedQuantity())
                .update();
    }
}

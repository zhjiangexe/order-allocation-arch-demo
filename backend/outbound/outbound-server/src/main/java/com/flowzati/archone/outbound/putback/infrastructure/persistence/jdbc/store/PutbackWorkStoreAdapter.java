package com.flowzati.archone.outbound.putback.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.putback.application.store.PutbackWorkStore;
import com.flowzati.archone.outbound.putback.domain.aggregate.PutbackWork;
import com.flowzati.archone.outbound.putback.domain.entity.PutbackLine;
import com.flowzati.archone.outbound.putback.domain.enums.PutbackWorkStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PutbackWorkStoreAdapter implements PutbackWorkStore {

    private static final String INSERT = """
      INSERT INTO outbound_putback_works (id, shipment_id, status, created_at)
      VALUES (:id, :shipmentId, :status, :createdAt)
      """;

    private static final String INSERT_LINE = """
      INSERT INTO outbound_putback_lines
             (pick_task_id, work_id, sku_code, source_location_id, expiry_date, picked_quantity)
      VALUES (:pickTaskId, :workId, :skuCode, :sourceLocationId, CAST(:expiryDate AS DATE), :pickedQuantity)
      """;

    private static final String UPDATE = """
      UPDATE outbound_putback_works SET status = :status WHERE id = :id
      """;

    private static final String UPDATE_LINE = """
      UPDATE outbound_putback_lines
         SET found_quantity = CAST(:foundQuantity AS INTEGER), put_back_quantity = :putBackQuantity,
             unreturned_quantity = :unreturnedQuantity
       WHERE pick_task_id = :pickTaskId
      """;

    private static final String LOCK = """
      SELECT id, shipment_id, status, created_at
        FROM outbound_putback_works
       WHERE id = :id
         FOR UPDATE
      """;

    private static final String LINES = """
      SELECT pick_task_id, sku_code, source_location_id, expiry_date, picked_quantity, found_quantity,
             put_back_quantity, unreturned_quantity
        FROM outbound_putback_lines
       WHERE work_id = :workId
       ORDER BY pick_task_id
      """;

    private static final String ID_BY_SHIPMENT = """
      SELECT id FROM outbound_putback_works WHERE shipment_id = :shipmentId
      """;

    private final JdbcClient jdbcClient;

    public PutbackWorkStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void create(PutbackWork work) {
        jdbcClient
                .sql(INSERT)
                .param("id", work.id())
                .param("shipmentId", work.shipmentId())
                .param("status", work.status().name())
                .param("createdAt", Timestamp.from(work.createdAt()))
                .update();
        for (PutbackLine line : work.lines()) {
            jdbcClient
                    .sql(INSERT_LINE)
                    .param("pickTaskId", line.pickTaskId())
                    .param("workId", work.id())
                    .param("skuCode", line.skuCode())
                    .param("sourceLocationId", line.sourceLocationId())
                    .param("expiryDate", line.expiryDate())
                    .param("pickedQuantity", line.pickedQuantity())
                    .update();
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(PutbackWork work) {
        jdbcClient
                .sql(UPDATE)
                .param("id", work.id())
                .param("status", work.status().name())
                .update();
        for (PutbackLine line : work.lines()) {
            jdbcClient
                    .sql(UPDATE_LINE)
                    .param("pickTaskId", line.pickTaskId())
                    .param("foundQuantity", line.foundQuantity())
                    .param("putBackQuantity", line.putBackQuantity())
                    .param("unreturnedQuantity", line.unreturnedQuantity())
                    .update();
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<PutbackWork> findByIdForUpdate(UUID putbackWorkId) {
        return jdbcClient
                .sql(LOCK)
                .param("id", putbackWorkId)
                .query((row, ignored) -> PutbackWork.rehydrate(
                        row.getObject("id", UUID.class),
                        row.getObject("shipment_id", UUID.class),
                        row.getTimestamp("created_at").toInstant(),
                        lines(putbackWorkId),
                        PutbackWorkStatus.valueOf(row.getString("status"))))
                .optional();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> findIdByShipmentId(UUID shipmentId) {
        return jdbcClient
                .sql(ID_BY_SHIPMENT)
                .param("shipmentId", shipmentId)
                .query(UUID.class)
                .optional();
    }

    private List<PutbackLine> lines(UUID workId) {
        return jdbcClient
                .sql(LINES)
                .param("workId", workId)
                .query(PutbackWorkStoreAdapter::toLine)
                .list();
    }

    private static PutbackLine toLine(ResultSet row, int ignored) throws SQLException {
        return PutbackLine.rehydrate(
                row.getObject("pick_task_id", UUID.class),
                row.getString("sku_code"),
                row.getObject("source_location_id", UUID.class),
                row.getObject("expiry_date", LocalDate.class),
                row.getInt("picked_quantity"),
                row.getObject("found_quantity", Integer.class),
                row.getInt("put_back_quantity"),
                row.getInt("unreturned_quantity"));
    }
}

package com.flowzati.archone.inventory.movement.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.inventory.movement.application.store.PickShortageStore;
import com.flowzati.archone.inventory.movement.domain.enums.PickShortageReason;
import com.flowzati.archone.inventory.movement.domain.enums.PickShortageStatus;
import com.flowzati.archone.inventory.movement.domain.valueobject.PickShortage;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PickShortageStoreAdapter implements PickShortageStore {

    private static final String INSERT = """
      INSERT INTO stock_pick_shortages
             (pick_task_id, stock_operation_id, move_id, location_id, recount_id, quantity, reason, status,
              reported_at, reported_by)
      VALUES (:pickTaskId, :stockOperationId, :moveId, :locationId, :recountId, :quantity, :reason, :status,
              :reportedAt, :reportedBy)
      """;

    private static final String SELECT = """
      SELECT shortage.pick_task_id, shortage.stock_operation_id, shortage.move_id, shortage.location_id,
             shortage.recount_id, shortage.quantity, shortage.reason, shortage.status, shortage.reported_at,
             shortage.reported_by
        FROM stock_pick_shortages shortage
      """;

    private static final String WAITING_OF_SKU = """
        JOIN stock_moves move ON move.id = shortage.move_id
        JOIN stock_locations location ON location.id = shortage.location_id
       WHERE shortage.status = 'WAITING'
         AND move.owner_id = :ownerId
         AND move.sku_code = :skuCode
         AND location.facility_id = :facilityId
      """;

    private static final String LONGEST_WAITING =
            SELECT + WAITING_OF_SKU + " ORDER BY shortage.reported_at, shortage.pick_task_id LIMIT 1";

    private static final String SUM_WAITING =
            "SELECT COALESCE(SUM(shortage.quantity), 0) FROM stock_pick_shortages shortage " + WAITING_OF_SKU;

    private final JdbcClient jdbcClient;

    public PickShortageStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public boolean exists(UUID pickTaskId) {
        return jdbcClient
                .sql("SELECT EXISTS (SELECT 1 FROM stock_pick_shortages WHERE pick_task_id = :pickTaskId)")
                .param("pickTaskId", pickTaskId)
                .query(Boolean.class)
                .single();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void create(PickShortage shortage) {
        jdbcClient
                .sql(INSERT)
                .param("pickTaskId", shortage.pickTaskId())
                .param("stockOperationId", shortage.stockOperationId())
                .param("moveId", shortage.moveId())
                .param("locationId", shortage.locationId())
                .param("recountId", shortage.recountId())
                .param("quantity", shortage.quantity())
                .param("reason", shortage.reason().name())
                .param("status", shortage.status().name())
                .param("reportedAt", Timestamp.from(shortage.reportedAt()))
                .param("reportedBy", shortage.reportedBy())
                .update();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void updateStatus(UUID pickTaskId, PickShortageStatus status) {
        jdbcClient
                .sql("UPDATE stock_pick_shortages SET status = :status WHERE pick_task_id = :pickTaskId")
                .param("status", status.name())
                .param("pickTaskId", pickTaskId)
                .update();
    }

    @Override
    public List<PickShortage> findWaitingByStockOperationId(UUID stockOperationId) {
        return List.copyOf(jdbcClient
                .sql(SELECT + """
                       WHERE shortage.stock_operation_id = :stockOperationId
                         AND shortage.status = 'WAITING'
                       ORDER BY shortage.reported_at, shortage.pick_task_id
                      """)
                .param("stockOperationId", stockOperationId)
                .query(PickShortageStoreAdapter::toShortage)
                .list());
    }

    @Override
    public Optional<PickShortage> findLongestWaiting(UUID ownerId, UUID facilityId, String skuCode) {
        return jdbcClient
                .sql(LONGEST_WAITING)
                .param("ownerId", ownerId)
                .param("facilityId", facilityId)
                .param("skuCode", skuCode)
                .query(PickShortageStoreAdapter::toShortage)
                .optional();
    }

    @Override
    public int sumWaitingQuantity(UUID ownerId, UUID facilityId, String skuCode) {
        return jdbcClient
                .sql(SUM_WAITING)
                .param("ownerId", ownerId)
                .param("facilityId", facilityId)
                .param("skuCode", skuCode)
                .query(Integer.class)
                .single();
    }

    private static PickShortage toShortage(ResultSet row, int rowNumber) throws SQLException {
        return new PickShortage(
                row.getObject("pick_task_id", UUID.class),
                row.getObject("stock_operation_id", UUID.class),
                row.getObject("move_id", UUID.class),
                row.getObject("location_id", UUID.class),
                row.getObject("recount_id", UUID.class),
                row.getInt("quantity"),
                PickShortageReason.valueOf(row.getString("reason")),
                PickShortageStatus.valueOf(row.getString("status")),
                row.getTimestamp("reported_at").toInstant(),
                row.getObject("reported_by", UUID.class));
    }
}

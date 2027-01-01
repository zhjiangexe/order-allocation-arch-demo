package com.flowzati.archone.outbound.shipment.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.outbound.shipment.application.result.ReleaseQueueEntry;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentQueueViewStore;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ShipmentQueueViewStoreAdapter implements ShipmentQueueViewStore {

    private static final String SELECT = """
      SELECT shipment.id, shipment.order_id, shipment.external_order_no, shipment.owner_id,
             shipment.delivery_method, shipment.carrier_id, shipment.status, shipment.wave_id,
             shipment.dispatch_by, shipment.release_priority, shipment.expedited_at, shipment.created_at,
             (SELECT count(*) FROM outbound_shipment_lines line WHERE line.shipment_id = shipment.id) AS line_count,
             (SELECT coalesce(sum(line.quantity), 0) FROM outbound_shipment_lines line
               WHERE line.shipment_id = shipment.id) AS unit_count,
             work.id AS picking_work_id, work.picker_id, work.started_at AS picking_started_at,
             (SELECT count(*) FROM outbound_pick_tasks task WHERE task.work_id = work.id) AS pick_task_count,
             (SELECT count(*) FROM outbound_pick_tasks task
               WHERE task.work_id = work.id AND task.status IN ('PICKED', 'SHORT_PICKED')) AS confirmed_pick_task_count,
             (SELECT COALESCE(sum(task.requested_quantity - task.picked_quantity), 0) FROM outbound_pick_tasks task
               WHERE task.work_id = work.id
                 AND task.shortage_status IN ('FINDING', 'WAITING_FOR_STOCK')) AS short_unit_count,
             COALESCE(work.status = 'PAUSED', false) AS waiting_for_stock, work.holding_place,
             (SELECT count(*) FROM outbound_cartons carton
               WHERE carton.shipment_id = shipment.id AND carton.status = 'PACKED') AS carton_count,
             member.load_id
        FROM outbound_shipments shipment
        LEFT JOIN outbound_picking_works work ON work.shipment_id = shipment.id
        LEFT JOIN outbound_load_shipments member ON member.shipment_id = shipment.id
       WHERE shipment.facility_id = :facilityId
         AND (shipment.status IN ('CREATED', 'WAITING_FOR_STOCK', 'RELEASED', 'PICKING', 'PICKED', 'PACKING')
              OR (shipment.status IN ('PACKED', 'STAGED') AND member.load_id IS NULL))
         %s
       ORDER BY shipment.expedited_at ASC NULLS LAST, shipment.release_priority DESC, shipment.dispatch_by,
                shipment.created_at, shipment.id
       LIMIT :limit
      """;

    private static final String ALL_OWNERS = SELECT.formatted("");
    private static final String OF_OWNERS = SELECT.formatted("AND shipment.owner_id IN (:ownerIds)");

    private final JdbcClient jdbcClient;

    public ShipmentQueueViewStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public List<ReleaseQueueEntry> findReleaseQueue(UUID facilityId, AccessibleOwners owners, int limit) {
        if (owners.unrestricted()) {
            return jdbcClient
                    .sql(ALL_OWNERS)
                    .param("facilityId", facilityId)
                    .param("limit", limit)
                    .query(ShipmentQueueViewStoreAdapter::toEntry)
                    .list();
        }
        if (owners.ownerIds().isEmpty()) {
            return List.of();
        }
        return jdbcClient
                .sql(OF_OWNERS)
                .param("facilityId", facilityId)
                .param("ownerIds", owners.ownerIds())
                .param("limit", limit)
                .query(ShipmentQueueViewStoreAdapter::toEntry)
                .list();
    }

    private static ReleaseQueueEntry toEntry(ResultSet row, int ignored) throws SQLException {
        Timestamp expeditedAt = row.getTimestamp("expedited_at");
        Timestamp pickingStartedAt = row.getTimestamp("picking_started_at");
        return new ReleaseQueueEntry(
                row.getObject("id", UUID.class),
                row.getObject("order_id", UUID.class),
                row.getString("external_order_no"),
                row.getObject("owner_id", UUID.class),
                DeliveryMethod.valueOf(row.getString("delivery_method")),
                row.getObject("carrier_id", UUID.class),
                ShipmentStatus.valueOf(row.getString("status")),
                row.getObject("wave_id", UUID.class),
                row.getTimestamp("dispatch_by").toInstant(),
                row.getInt("release_priority"),
                expeditedAt == null ? null : expeditedAt.toInstant(),
                row.getTimestamp("created_at").toInstant(),
                row.getInt("line_count"),
                row.getInt("unit_count"),
                row.getObject("picking_work_id", UUID.class),
                row.getObject("picker_id", UUID.class),
                pickingStartedAt == null ? null : pickingStartedAt.toInstant(),
                row.getInt("pick_task_count"),
                row.getInt("confirmed_pick_task_count"),
                row.getInt("short_unit_count"),
                row.getBoolean("waiting_for_stock"),
                row.getString("holding_place"),
                row.getInt("carton_count"),
                row.getObject("load_id", UUID.class));
    }
}

package com.flowzati.archone.outbound.process.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.outbound.process.application.result.PutbackWorkView;
import com.flowzati.archone.outbound.process.application.result.PutbackWorkView.Line;
import com.flowzati.archone.outbound.process.application.result.PutbackWorkView.PackedCarton;
import com.flowzati.archone.outbound.process.application.store.PutbackWorkViewStore;
import com.flowzati.archone.outbound.putback.domain.enums.PutbackWorkStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class PutbackWorkViewStoreAdapter implements PutbackWorkViewStore {

    private static final String WORKS = """
      SELECT work.id, work.shipment_id, work.status, shipment.order_id, shipment.external_order_no,
             shipment.owner_id, shipment.facility_id, shipment.cancellation_requested_at,
             shipment.cancellation_reason, picking.holding_place
        FROM outbound_putback_works work
        JOIN outbound_shipments shipment ON shipment.id = work.shipment_id
        LEFT JOIN outbound_picking_works picking ON picking.shipment_id = work.shipment_id
       WHERE %s
       ORDER BY work.created_at, work.id
       LIMIT :limit
      """;

    private static final String UNFINISHED =
            WORKS.formatted("shipment.facility_id = :facilityId AND work.status <> 'COMPLETED'");
    private static final String UNFINISHED_OF_OWNERS = WORKS.formatted("shipment.facility_id = :facilityId"
            + " AND work.status <> 'COMPLETED' AND shipment.owner_id IN (:ownerIds)");
    private static final String BY_ID = WORKS.formatted("work.id = :id");

    private static final String LINES = """
      SELECT line.work_id, line.pick_task_id, line.sku_code, line.source_location_id, line.expiry_date,
             line.picked_quantity, line.found_quantity, line.put_back_quantity, line.unreturned_quantity,
             task.picked_by, task.confirmed_at
        FROM outbound_putback_lines line
        JOIN outbound_pick_tasks task ON task.id = line.pick_task_id
       WHERE line.work_id IN (:workIds)
       ORDER BY line.sku_code, line.pick_task_id
      """;

    private static final String CARTONS = """
      SELECT work.id AS work_id, carton.carton_no, door.code AS dock_door_code, carton.load_id IS NOT NULL AS loaded
        FROM outbound_putback_works work
        JOIN outbound_cartons carton ON carton.shipment_id = work.shipment_id AND carton.status = 'PACKED'
        LEFT JOIN outbound_dock_doors door ON door.id = carton.dock_door_id
       WHERE work.id IN (:workIds)
         AND work.status = 'FINDING'
       ORDER BY carton.carton_no
      """;

    private final JdbcClient jdbcClient;

    public PutbackWorkViewStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public List<PutbackWorkView> findUnfinished(UUID facilityId, AccessibleOwners owners, int limit) {
        if (owners.unrestricted()) {
            return withDetails(jdbcClient
                    .sql(UNFINISHED)
                    .param("facilityId", facilityId)
                    .param("limit", limit)
                    .query(PutbackWorkViewStoreAdapter::toWork)
                    .list());
        }
        if (owners.ownerIds().isEmpty()) {
            return List.of();
        }
        return withDetails(jdbcClient
                .sql(UNFINISHED_OF_OWNERS)
                .param("facilityId", facilityId)
                .param("ownerIds", owners.ownerIds())
                .param("limit", limit)
                .query(PutbackWorkViewStoreAdapter::toWork)
                .list());
    }

    @Override
    public PutbackWorkView get(UUID putbackWorkId) {
        return withDetails(List.of(jdbcClient
                        .sql(BY_ID)
                        .param("id", putbackWorkId)
                        .param("limit", 1)
                        .query(PutbackWorkViewStoreAdapter::toWork)
                        .single()))
                .getFirst();
    }

    private List<PutbackWorkView> withDetails(List<PutbackWorkView> works) {
        if (works.isEmpty()) {
            return works;
        }
        List<UUID> workIds = works.stream().map(PutbackWorkView::putbackWorkId).toList();
        Map<UUID, List<Line>> lines = new HashMap<>();
        jdbcClient.sql(LINES).param("workIds", workIds).query(row -> {
            lines.computeIfAbsent(row.getObject("work_id", UUID.class), ignored -> new ArrayList<>())
                    .add(toLine(row));
        });
        Map<UUID, List<PackedCarton>> cartons = new HashMap<>();
        jdbcClient.sql(CARTONS).param("workIds", workIds).query(row -> {
            cartons.computeIfAbsent(row.getObject("work_id", UUID.class), ignored -> new ArrayList<>())
                    .add(new PackedCarton(
                            row.getString("carton_no"), row.getString("dock_door_code"), row.getBoolean("loaded")));
        });
        return works.stream()
                .map(work -> work.with(
                        lines.getOrDefault(work.putbackWorkId(), List.of()),
                        cartons.getOrDefault(work.putbackWorkId(), List.of())))
                .toList();
    }

    private static PutbackWorkView toWork(ResultSet row, int ignored) throws SQLException {
        return new PutbackWorkView(
                row.getObject("id", UUID.class),
                row.getObject("shipment_id", UUID.class),
                row.getObject("order_id", UUID.class),
                row.getString("external_order_no"),
                row.getObject("owner_id", UUID.class),
                row.getObject("facility_id", UUID.class),
                PutbackWorkStatus.valueOf(row.getString("status")),
                row.getTimestamp("cancellation_requested_at").toInstant(),
                row.getString("cancellation_reason"),
                row.getString("holding_place"),
                List.of(),
                List.of());
    }

    private static Line toLine(ResultSet row) throws SQLException {
        return new Line(
                row.getObject("pick_task_id", UUID.class),
                row.getString("sku_code"),
                row.getObject("source_location_id", UUID.class),
                row.getObject("expiry_date", LocalDate.class),
                row.getInt("picked_quantity"),
                row.getObject("found_quantity", Integer.class),
                row.getInt("put_back_quantity"),
                row.getInt("unreturned_quantity"),
                row.getObject("picked_by", UUID.class),
                row.getTimestamp("confirmed_at").toInstant());
    }
}

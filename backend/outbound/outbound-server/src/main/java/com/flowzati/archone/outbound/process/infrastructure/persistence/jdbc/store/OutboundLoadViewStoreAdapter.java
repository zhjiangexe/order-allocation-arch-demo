package com.flowzati.archone.outbound.process.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.process.application.result.OutboundLoadView;
import com.flowzati.archone.outbound.process.application.result.OutboundLoadView.LoadShipment;
import com.flowzati.archone.outbound.process.application.store.OutboundLoadViewStore;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class OutboundLoadViewStoreAdapter implements OutboundLoadViewStore {

    private static final String LOADS = """
      SELECT load.id, load.facility_id, load.delivery_method, load.carrier_id, load.dock_door_id,
             door.code AS dock_door_code, load.planned_departure_at, load.opened_at, load.opened_by
        FROM outbound_loads load
        JOIN outbound_dock_doors door ON door.id = load.dock_door_id
       WHERE load.facility_id = :facilityId
       ORDER BY load.planned_departure_at, load.id
       LIMIT :limit
      """;

    /** 移除的箱子不算；取消的箱子只用來判斷門口是不是還有東西要拿走。 */
    private static final String SHIPMENTS = """
      SELECT member.load_id, shipment.id, shipment.order_id, shipment.external_order_no, shipment.owner_id,
             shipment.status, shipment.dispatch_by, shipment.staging_required,
             count(carton.id) FILTER (WHERE carton.status = 'PACKED') AS carton_count,
             count(carton.id) FILTER (
               WHERE carton.status = 'PACKED' AND carton.dock_door_id = load.dock_door_id) AS cartons_at_door,
             coalesce(array_agg(DISTINCT door.code ORDER BY door.code) FILTER (WHERE door.code IS NOT NULL),
                      '{}') AS occupied_dock_door_codes
        FROM outbound_load_shipments member
        JOIN outbound_loads load ON load.id = member.load_id
        JOIN outbound_shipments shipment ON shipment.id = member.shipment_id
        LEFT JOIN outbound_cartons carton ON carton.shipment_id = shipment.id AND carton.status <> 'REMOVED'
        LEFT JOIN outbound_dock_doors door ON door.id = carton.dock_door_id
       WHERE member.load_id IN (:loadIds)
       GROUP BY member.load_id, shipment.id
       ORDER BY shipment.dispatch_by, shipment.external_order_no, shipment.id
      """;

    private final JdbcClient jdbcClient;

    public OutboundLoadViewStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public List<OutboundLoadView> findByFacility(UUID facilityId, int limit) {
        List<OutboundLoadView> loads = jdbcClient
                .sql(LOADS)
                .param("facilityId", facilityId)
                .param("limit", limit)
                .query(OutboundLoadViewStoreAdapter::toLoad)
                .list();
        if (loads.isEmpty()) {
            return loads;
        }
        Map<UUID, List<LoadShipment>> shipments = new HashMap<>();
        jdbcClient
                .sql(SHIPMENTS)
                .param("loadIds", loads.stream().map(OutboundLoadView::loadId).toList())
                .query(row -> {
                    shipments
                            .computeIfAbsent(row.getObject("load_id", UUID.class), ignored -> new ArrayList<>())
                            .add(toShipment(row));
                });
        return loads.stream()
                .map(load -> load.withShipments(shipments.getOrDefault(load.loadId(), List.of())))
                .toList();
    }

    private static OutboundLoadView toLoad(ResultSet row, int ignored) throws SQLException {
        return new OutboundLoadView(
                row.getObject("id", UUID.class),
                row.getObject("facility_id", UUID.class),
                DeliveryMethod.valueOf(row.getString("delivery_method")),
                row.getObject("carrier_id", UUID.class),
                row.getObject("dock_door_id", UUID.class),
                row.getString("dock_door_code"),
                row.getTimestamp("planned_departure_at").toInstant(),
                row.getTimestamp("opened_at").toInstant(),
                row.getObject("opened_by", UUID.class),
                List.of());
    }

    private static LoadShipment toShipment(ResultSet row) throws SQLException {
        Array dockDoorCodes = row.getArray("occupied_dock_door_codes");
        return new LoadShipment(
                row.getObject("id", UUID.class),
                row.getObject("order_id", UUID.class),
                row.getString("external_order_no"),
                row.getObject("owner_id", UUID.class),
                ShipmentStatus.valueOf(row.getString("status")),
                row.getTimestamp("dispatch_by").toInstant(),
                row.getObject("staging_required", Boolean.class),
                row.getInt("carton_count"),
                row.getInt("cartons_at_door"),
                List.of((String[]) dockDoorCodes.getArray()));
    }
}

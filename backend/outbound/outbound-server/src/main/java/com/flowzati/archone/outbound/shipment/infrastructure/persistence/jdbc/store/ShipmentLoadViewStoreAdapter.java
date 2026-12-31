package com.flowzati.archone.outbound.shipment.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.shipment.application.result.ShipmentLoadView;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentLoadViewStore;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ShipmentLoadViewStoreAdapter implements ShipmentLoadViewStore {

    private static final String BY_SHIPMENT = """
      SELECT load.id, load.status, door.code AS dock_door_code, load.planned_departure_at, load.handed_over_at,
             load.receiver_name
        FROM outbound_load_shipments member
        JOIN outbound_loads load ON load.id = member.load_id
        JOIN outbound_dock_doors door ON door.id = load.dock_door_id
       WHERE member.shipment_id = :shipmentId
      """;

    private final JdbcClient jdbcClient;

    public ShipmentLoadViewStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<ShipmentLoadView> findByShipmentId(UUID shipmentId) {
        return jdbcClient
                .sql(BY_SHIPMENT)
                .param("shipmentId", shipmentId)
                .query(ShipmentLoadViewStoreAdapter::toView)
                .optional();
    }

    private static ShipmentLoadView toView(ResultSet row, int ignored) throws SQLException {
        Timestamp handedOverAt = row.getTimestamp("handed_over_at");
        return new ShipmentLoadView(
                row.getObject("id", UUID.class),
                row.getString("status"),
                row.getString("dock_door_code"),
                row.getTimestamp("planned_departure_at").toInstant(),
                handedOverAt == null ? null : handedOverAt.toInstant(),
                row.getString("receiver_name"));
    }
}

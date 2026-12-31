package com.flowzati.archone.outbound.loading.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.loading.application.store.OutboundLoadStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import com.flowzati.archone.outbound.loading.domain.valueobject.OutboundLoadDetails;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import java.sql.Timestamp;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class OutboundLoadStoreAdapter implements OutboundLoadStore {

    private static final String INSERT = """
      INSERT INTO outbound_loads
          (id, facility_id, delivery_method, carrier_id, dock_door_id, planned_departure_at, opened_at, opened_by)
      VALUES (:id, :facilityId, :deliveryMethod, CAST(:carrierId AS UUID), :dockDoorId, :plannedDepartureAt,
              :openedAt, CAST(:openedBy AS UUID))
      """;

    private static final String UPDATE = """
      UPDATE outbound_loads SET dock_door_id = :dockDoorId, planned_departure_at = :plannedDepartureAt WHERE id = :id
      """;

    private static final String BY_ID = """
      SELECT facility_id, delivery_method, carrier_id, dock_door_id, planned_departure_at, opened_at, opened_by
        FROM outbound_loads
       WHERE id = :id
      """;

    private static final String SHIPMENTS = """
      SELECT shipment_id FROM outbound_load_shipments WHERE load_id = :id ORDER BY shipment_id
      """;

    private static final String LOAD_OF_SHIPMENT = """
      SELECT load_id FROM outbound_load_shipments WHERE shipment_id = :shipmentId
      """;

    private static final String INSERT_SHIPMENT = """
      INSERT INTO outbound_load_shipments (shipment_id, load_id) VALUES (:shipmentId, :id)
      """;

    private static final String DELETE_SHIPMENT = """
      DELETE FROM outbound_load_shipments WHERE shipment_id = :shipmentId AND load_id = :id
      """;

    private final JdbcClient jdbcClient;

    public OutboundLoadStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void create(OutboundLoad load) {
        jdbcClient
                .sql(INSERT)
                .param("id", load.id())
                .param("facilityId", load.facilityId())
                .param("deliveryMethod", load.deliveryMethod().name())
                .param("carrierId", load.carrierId())
                .param("dockDoorId", load.details().dockDoorId())
                .param("plannedDepartureAt", Timestamp.from(load.details().plannedDepartureAt()))
                .param("openedAt", Timestamp.from(load.openedAt()))
                .param("openedBy", load.openedBy())
                .update();
        saveShipments(load);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(OutboundLoad load) {
        jdbcClient
                .sql(UPDATE)
                .param("id", load.id())
                .param("dockDoorId", load.details().dockDoorId())
                .param("plannedDepartureAt", Timestamp.from(load.details().plannedDepartureAt()))
                .update();
        saveShipments(load);
    }

    private void saveShipments(OutboundLoad load) {
        Set<UUID> stored = new HashSet<>(shipmentIds(load.id()));
        for (UUID shipmentId : load.shipmentIds()) {
            if (!stored.remove(shipmentId)) {
                jdbcClient
                        .sql(INSERT_SHIPMENT)
                        .param("id", load.id())
                        .param("shipmentId", shipmentId)
                        .update();
            }
        }
        for (UUID removed : stored) {
            jdbcClient
                    .sql(DELETE_SHIPMENT)
                    .param("id", load.id())
                    .param("shipmentId", removed)
                    .update();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OutboundLoad> findById(UUID facilityId, UUID loadId) {
        return read(loadId, "").filter(load -> load.facilityId().equals(facilityId));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<OutboundLoad> findByIdForUpdate(UUID facilityId, UUID loadId) {
        return read(loadId, " FOR UPDATE").filter(load -> load.facilityId().equals(facilityId));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OutboundLoad> findByShipmentId(UUID shipmentId) {
        return loadIdOf(shipmentId).flatMap(loadId -> read(loadId, ""));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<OutboundLoad> findByShipmentIdForShare(UUID shipmentId) {
        // 等鎖的時候這張單可能剛被移出，所以鎖到之後再確認一次。
        return loadIdOf(shipmentId)
                .flatMap(loadId -> read(loadId, " FOR SHARE"))
                .filter(load -> load.shipmentIds().contains(shipmentId));
    }

    private Optional<UUID> loadIdOf(UUID shipmentId) {
        return jdbcClient
                .sql(LOAD_OF_SHIPMENT)
                .param("shipmentId", shipmentId)
                .query(UUID.class)
                .optional();
    }

    /** 先鎖班車再讀它的出貨單，讀到的才是鎖住之後的內容。 */
    private Optional<OutboundLoad> read(UUID loadId, String lock) {
        return jdbcClient
                .sql(BY_ID + lock)
                .param("id", loadId)
                .query((row, ignored) -> new OutboundLoad(
                        loadId,
                        row.getObject("facility_id", UUID.class),
                        DeliveryMethod.valueOf(row.getString("delivery_method")),
                        row.getObject("carrier_id", UUID.class),
                        new OutboundLoadDetails(
                                row.getObject("dock_door_id", UUID.class),
                                row.getTimestamp("planned_departure_at").toInstant()),
                        List.of(),
                        row.getTimestamp("opened_at").toInstant(),
                        row.getObject("opened_by", UUID.class)))
                .optional()
                .map(load -> {
                    shipmentIds(loadId).forEach(load::addShipment);
                    return load;
                });
    }

    private List<UUID> shipmentIds(UUID loadId) {
        return jdbcClient.sql(SHIPMENTS).param("id", loadId).query(UUID.class).list();
    }
}

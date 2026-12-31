package com.flowzati.archone.outbound.loading.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.loading.application.result.OutboundLoadRecordView;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadRecordStore;
import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadRecordType;
import com.flowzati.archone.outbound.loading.domain.valueobject.OutboundLoadDetails;
import com.flowzati.archone.outbound.loading.domain.valueobject.OutboundLoadRecord;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class OutboundLoadRecordStoreAdapter implements OutboundLoadRecordStore {

    private static final String INSERT = """
      INSERT INTO outbound_load_records
          (load_id, type, dock_door_id_before, planned_departure_at_before, dock_door_id, planned_departure_at,
           shipment_id, reason, recorded_at, recorded_by)
      VALUES (:loadId, :type, CAST(:dockDoorIdBefore AS UUID), CAST(:plannedDepartureAtBefore AS TIMESTAMPTZ),
              :dockDoorId, :plannedDepartureAt, CAST(:shipmentId AS UUID), CAST(:reason AS VARCHAR), :recordedAt,
              CAST(:recordedBy AS UUID))
      """;

    private static final String BY_LOAD = """
      SELECT record.type, record.recorded_at, door_before.code AS dock_door_code_before,
             record.planned_departure_at_before, door.code AS dock_door_code, record.planned_departure_at,
             shipment.external_order_no, record.recorded_by, record.reason,
             CASE WHEN record.type = 'HANDED_OVER' THEN load.receiver_name END AS receiver_name
        FROM outbound_load_records record
        JOIN outbound_loads load ON load.id = record.load_id
        JOIN outbound_dock_doors door ON door.id = record.dock_door_id
        LEFT JOIN outbound_dock_doors door_before ON door_before.id = record.dock_door_id_before
        LEFT JOIN outbound_shipments shipment ON shipment.id = record.shipment_id
       WHERE record.load_id = :loadId
       ORDER BY record.id DESC
      """;

    private final JdbcClient jdbcClient;

    public OutboundLoadRecordStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(OutboundLoadRecord loadRecord) {
        OutboundLoadDetails before = loadRecord.before();
        jdbcClient
                .sql(INSERT)
                .param("loadId", loadRecord.loadId())
                .param("type", loadRecord.type().name())
                .param("dockDoorIdBefore", before == null ? null : before.dockDoorId())
                .param("plannedDepartureAtBefore", before == null ? null : Timestamp.from(before.plannedDepartureAt()))
                .param("dockDoorId", loadRecord.after().dockDoorId())
                .param("plannedDepartureAt", Timestamp.from(loadRecord.after().plannedDepartureAt()))
                .param("shipmentId", loadRecord.shipmentId())
                .param("reason", loadRecord.reason())
                .param("recordedAt", Timestamp.from(loadRecord.at()))
                .param("recordedBy", loadRecord.userId())
                .update();
    }

    @Override
    public List<OutboundLoadRecordView> findByLoad(UUID loadId) {
        return jdbcClient
                .sql(BY_LOAD)
                .param("loadId", loadId)
                .query(OutboundLoadRecordStoreAdapter::toView)
                .list();
    }

    private static OutboundLoadRecordView toView(ResultSet row, int ignored) throws SQLException {
        Timestamp plannedBefore = row.getTimestamp("planned_departure_at_before");
        return new OutboundLoadRecordView(
                OutboundLoadRecordType.valueOf(row.getString("type")),
                row.getTimestamp("recorded_at").toInstant(),
                row.getString("dock_door_code_before"),
                plannedBefore == null ? null : plannedBefore.toInstant(),
                row.getString("dock_door_code"),
                row.getTimestamp("planned_departure_at").toInstant(),
                row.getString("external_order_no"),
                row.getObject("recorded_by", UUID.class),
                row.getString("reason"),
                row.getString("receiver_name"));
    }
}

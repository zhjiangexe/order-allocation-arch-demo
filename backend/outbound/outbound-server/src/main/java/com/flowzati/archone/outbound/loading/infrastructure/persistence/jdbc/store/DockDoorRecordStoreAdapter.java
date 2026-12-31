package com.flowzati.archone.outbound.loading.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.loading.application.store.DockDoorRecordStore;
import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorDetails;
import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorRecord;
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
public class DockDoorRecordStoreAdapter implements DockDoorRecordStore {

    private static final String INSERT = """
      INSERT INTO outbound_dock_door_records
          (dock_door_id, code_before, name_before, disabled_before, code, name, disabled,
           reason, recorded_at, recorded_by)
      VALUES (:dockDoorId, CAST(:codeBefore AS VARCHAR), CAST(:nameBefore AS VARCHAR),
              CAST(:disabledBefore AS BOOLEAN), :code, :name, :disabled,
              CAST(:reason AS VARCHAR), :recordedAt, CAST(:recordedBy AS UUID))
      """;

    private static final String BY_DOCK_DOOR = """
      SELECT dock_door_id, code_before, name_before, disabled_before, code, name, disabled,
             reason, recorded_at, recorded_by
        FROM outbound_dock_door_records
       WHERE dock_door_id = :dockDoorId
       ORDER BY id DESC
      """;

    private final JdbcClient jdbcClient;

    public DockDoorRecordStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(DockDoorRecord dockDoorRecord) {
        DockDoorDetails before = dockDoorRecord.before();
        DockDoorDetails after = dockDoorRecord.after();
        jdbcClient
                .sql(INSERT)
                .param("dockDoorId", dockDoorRecord.dockDoorId())
                .param("codeBefore", before == null ? null : before.code())
                .param("nameBefore", before == null ? null : before.name())
                .param("disabledBefore", before == null ? null : before.disabled())
                .param("code", after.code())
                .param("name", after.name())
                .param("disabled", after.disabled())
                .param("reason", dockDoorRecord.reason())
                .param("recordedAt", Timestamp.from(dockDoorRecord.at()))
                .param("recordedBy", dockDoorRecord.userId())
                .update();
    }

    @Override
    public List<DockDoorRecord> findByDockDoor(UUID dockDoorId) {
        return jdbcClient
                .sql(BY_DOCK_DOOR)
                .param("dockDoorId", dockDoorId)
                .query(DockDoorRecordStoreAdapter::toRecord)
                .list();
    }

    private static DockDoorRecord toRecord(ResultSet row, int rowNumber) throws SQLException {
        String codeBefore = row.getString("code_before");
        DockDoorDetails before = codeBefore == null
                ? null
                : new DockDoorDetails(codeBefore, row.getString("name_before"), row.getBoolean("disabled_before"));
        return new DockDoorRecord(
                row.getObject("dock_door_id", UUID.class),
                before,
                new DockDoorDetails(row.getString("code"), row.getString("name"), row.getBoolean("disabled")),
                row.getString("reason"),
                row.getTimestamp("recorded_at").toInstant(),
                row.getObject("recorded_by", UUID.class));
    }
}

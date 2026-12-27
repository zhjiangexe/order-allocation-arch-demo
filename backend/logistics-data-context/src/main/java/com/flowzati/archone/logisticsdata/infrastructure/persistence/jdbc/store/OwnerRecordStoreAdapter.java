package com.flowzati.archone.logisticsdata.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.logisticsdata.application.store.OwnerRecordStore;
import com.flowzati.archone.logisticsdata.domain.valueobject.OwnerDetails;
import com.flowzati.archone.logisticsdata.domain.valueobject.OwnerRecord;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class OwnerRecordStoreAdapter implements OwnerRecordStore {

    private static final String INSERT = """
      INSERT INTO owner_records
          (owner_id, code_before, name_before, facility_ids_before, code, name, facility_ids,
           reason, recorded_at, recorded_by)
      VALUES (:ownerId, CAST(:codeBefore AS VARCHAR), CAST(:nameBefore AS VARCHAR), :facilityIdsBefore,
              :code, :name, :facilityIds, CAST(:reason AS VARCHAR), :recordedAt, CAST(:recordedBy AS UUID))
      """;

    private static final String BY_OWNER = """
      SELECT owner_id, code_before, name_before, facility_ids_before, code, name, facility_ids,
             reason, recorded_at, recorded_by
        FROM owner_records
       WHERE owner_id = :ownerId
       ORDER BY id DESC
      """;

    private final JdbcClient jdbcClient;

    public OwnerRecordStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(OwnerRecord ownerRecord) {
        OwnerDetails before = ownerRecord.before();
        jdbcClient
                .sql(INSERT)
                .param("ownerId", ownerRecord.ownerId())
                .param("codeBefore", before == null ? null : before.code())
                .param("nameBefore", before == null ? null : before.name())
                .param("facilityIdsBefore", uuidArray(before), Types.ARRAY)
                .param("code", ownerRecord.after().code())
                .param("name", ownerRecord.after().name())
                .param("facilityIds", uuidArray(ownerRecord.after()), Types.ARRAY)
                .param("reason", ownerRecord.reason())
                .param("recordedAt", Timestamp.from(ownerRecord.at()))
                .param("recordedBy", ownerRecord.userId())
                .update();
    }

    @Override
    public List<OwnerRecord> findByOwner(UUID ownerId) {
        return jdbcClient
                .sql(BY_OWNER)
                .param("ownerId", ownerId)
                .query(OwnerRecordStoreAdapter::toRecord)
                .list();
    }

    private static SqlArrayValue uuidArray(OwnerDetails details) {
        return details == null
                ? null
                : new SqlArrayValue("uuid", details.facilityIds().toArray());
    }

    private static OwnerRecord toRecord(ResultSet row, int rowNumber) throws SQLException {
        String codeBefore = row.getString("code_before");
        return new OwnerRecord(
                row.getObject("owner_id", UUID.class),
                codeBefore == null
                        ? null
                        : new OwnerDetails(
                                codeBefore, row.getString("name_before"), facilityIds(row, "facility_ids_before")),
                new OwnerDetails(row.getString("code"), row.getString("name"), facilityIds(row, "facility_ids")),
                row.getString("reason"),
                row.getTimestamp("recorded_at").toInstant(),
                row.getObject("recorded_by", UUID.class));
    }

    private static List<UUID> facilityIds(ResultSet row, String column) throws SQLException {
        return List.of((UUID[]) row.getArray(column).getArray());
    }
}

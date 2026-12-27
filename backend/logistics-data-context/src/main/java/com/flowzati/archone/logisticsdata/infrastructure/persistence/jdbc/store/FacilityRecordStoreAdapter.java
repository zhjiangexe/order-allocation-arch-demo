package com.flowzati.archone.logisticsdata.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.logisticsdata.application.store.FacilityRecordStore;
import com.flowzati.archone.logisticsdata.domain.valueobject.CodeAndName;
import com.flowzati.archone.logisticsdata.domain.valueobject.FacilityRecord;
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
public class FacilityRecordStoreAdapter implements FacilityRecordStore {

    private static final String INSERT = """
      INSERT INTO facility_records
          (facility_id, code_before, name_before, code, name, reason, recorded_at, recorded_by)
      VALUES (:facilityId, CAST(:codeBefore AS VARCHAR), CAST(:nameBefore AS VARCHAR), :code, :name,
              CAST(:reason AS VARCHAR), :recordedAt, CAST(:recordedBy AS UUID))
      """;

    private static final String BY_ID = """
      SELECT facility_id, code_before, name_before, code, name, reason, recorded_at, recorded_by
        FROM facility_records
       WHERE facility_id = :facilityId
       ORDER BY id DESC
      """;

    private final JdbcClient jdbcClient;

    public FacilityRecordStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(FacilityRecord facilityRecord) {
        CodeAndName before = facilityRecord.before();
        jdbcClient
                .sql(INSERT)
                .param("facilityId", facilityRecord.facilityId())
                .param("codeBefore", before == null ? null : before.code())
                .param("nameBefore", before == null ? null : before.name())
                .param("code", facilityRecord.after().code())
                .param("name", facilityRecord.after().name())
                .param("reason", facilityRecord.reason())
                .param("recordedAt", Timestamp.from(facilityRecord.at()))
                .param("recordedBy", facilityRecord.userId())
                .update();
    }

    @Override
    public List<FacilityRecord> findByFacility(UUID facilityId) {
        return jdbcClient
                .sql(BY_ID)
                .param("facilityId", facilityId)
                .query(FacilityRecordStoreAdapter::toRecord)
                .list();
    }

    private static FacilityRecord toRecord(ResultSet row, int rowNumber) throws SQLException {
        String codeBefore = row.getString("code_before");
        return new FacilityRecord(
                row.getObject("facility_id", UUID.class),
                codeBefore == null ? null : new CodeAndName(codeBefore, row.getString("name_before")),
                new CodeAndName(row.getString("code"), row.getString("name")),
                row.getString("reason"),
                row.getTimestamp("recorded_at").toInstant(),
                row.getObject("recorded_by", UUID.class));
    }
}

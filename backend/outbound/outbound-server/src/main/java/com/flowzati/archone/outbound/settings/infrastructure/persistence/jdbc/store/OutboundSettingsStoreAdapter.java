package com.flowzati.archone.outbound.settings.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.settings.application.store.OutboundSettingsStore;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettings;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettingsRecord;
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
public class OutboundSettingsStoreAdapter implements OutboundSettingsStore {

    private static final String FIND = """
      SELECT staging_required
        FROM outbound_facility_settings
       WHERE facility_id = :facilityId
      """;

    private static final String INSERT_DEFAULTS = """
      INSERT INTO outbound_facility_settings (facility_id, staging_required)
      VALUES (:facilityId, :stagingRequired)
      ON CONFLICT (facility_id) DO NOTHING
      """;

    private static final String UPDATE = """
      UPDATE outbound_facility_settings
         SET staging_required = :stagingRequired
       WHERE facility_id = :facilityId
      """;

    private static final String INSERT_RECORD = """
      INSERT INTO outbound_facility_settings_records
          (facility_id, staging_required_before, staging_required, reason, recorded_at, recorded_by)
      VALUES (:facilityId, :stagingRequiredBefore, :stagingRequired, :reason, :recordedAt, CAST(:recordedBy AS UUID))
      """;

    private static final String FIND_RECORDS = """
      SELECT facility_id, staging_required_before, staging_required, reason, recorded_at, recorded_by
        FROM outbound_facility_settings_records
       WHERE facility_id = :facilityId
       ORDER BY id DESC
      """;

    private final JdbcClient jdbcClient;

    public OutboundSettingsStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public OutboundSettings findByFacility(UUID facilityId) {
        return jdbcClient
                .sql(FIND)
                .param("facilityId", facilityId)
                .query(Boolean.class)
                .optional()
                .map(OutboundSettings::new)
                .orElseGet(OutboundSettings::defaults);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public OutboundSettings findByFacilityForUpdate(UUID facilityId) {
        // 還沒有設定的倉庫沒有資料列可以鎖，先補上預設值；兩個人同時第一次修改也會排隊。
        jdbcClient
                .sql(INSERT_DEFAULTS)
                .param("facilityId", facilityId)
                .param("stagingRequired", OutboundSettings.defaults().stagingRequired())
                .update();
        return new OutboundSettings(jdbcClient
                .sql(FIND + " FOR UPDATE")
                .param("facilityId", facilityId)
                .query(Boolean.class)
                .single());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(OutboundSettingsRecord change) {
        jdbcClient
                .sql(UPDATE)
                .param("facilityId", change.facilityId())
                .param("stagingRequired", change.after().stagingRequired())
                .update();
        jdbcClient
                .sql(INSERT_RECORD)
                .param("facilityId", change.facilityId())
                .param("stagingRequiredBefore", change.before().stagingRequired())
                .param("stagingRequired", change.after().stagingRequired())
                .param("reason", change.reason())
                .param("recordedAt", Timestamp.from(change.at()))
                .param("recordedBy", change.userId())
                .update();
    }

    @Override
    public List<OutboundSettingsRecord> findRecords(UUID facilityId) {
        return jdbcClient
                .sql(FIND_RECORDS)
                .param("facilityId", facilityId)
                .query(OutboundSettingsStoreAdapter::toRecord)
                .list();
    }

    private static OutboundSettingsRecord toRecord(ResultSet row, int rowNumber) throws SQLException {
        return new OutboundSettingsRecord(
                row.getObject("facility_id", UUID.class),
                new OutboundSettings(row.getBoolean("staging_required_before")),
                new OutboundSettings(row.getBoolean("staging_required")),
                row.getString("reason"),
                row.getTimestamp("recorded_at").toInstant(),
                row.getObject("recorded_by", UUID.class));
    }
}

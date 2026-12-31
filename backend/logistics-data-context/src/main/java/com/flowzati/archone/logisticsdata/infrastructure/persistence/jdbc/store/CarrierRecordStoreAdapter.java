package com.flowzati.archone.logisticsdata.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.logisticsdata.application.store.CarrierRecordStore;
import com.flowzati.archone.logisticsdata.domain.valueobject.CarrierDetails;
import com.flowzati.archone.logisticsdata.domain.valueobject.CarrierRecord;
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
public class CarrierRecordStoreAdapter implements CarrierRecordStore {

    private static final String INSERT = """
      INSERT INTO carrier_records
          (carrier_id, code_before, name_before, weight_required_before, shared_tracking_no_allowed_before,
           disabled_before, code, name, weight_required, shared_tracking_no_allowed, disabled,
           reason, recorded_at, recorded_by)
      VALUES (:carrierId, CAST(:codeBefore AS VARCHAR), CAST(:nameBefore AS VARCHAR),
              CAST(:weightRequiredBefore AS BOOLEAN), CAST(:sharedTrackingNoAllowedBefore AS BOOLEAN),
              CAST(:disabledBefore AS BOOLEAN), :code, :name, :weightRequired, :sharedTrackingNoAllowed, :disabled,
              CAST(:reason AS VARCHAR), :recordedAt, CAST(:recordedBy AS UUID))
      """;

    private static final String BY_ID = """
      SELECT carrier_id, code_before, name_before, weight_required_before, shared_tracking_no_allowed_before,
             disabled_before, code, name, weight_required, shared_tracking_no_allowed, disabled,
             reason, recorded_at, recorded_by
        FROM carrier_records
       WHERE carrier_id = :carrierId
       ORDER BY id DESC
      """;

    private final JdbcClient jdbcClient;

    public CarrierRecordStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(CarrierRecord carrierRecord) {
        CarrierDetails before = carrierRecord.before();
        CarrierDetails after = carrierRecord.after();
        jdbcClient
                .sql(INSERT)
                .param("carrierId", carrierRecord.carrierId())
                .param("codeBefore", before == null ? null : before.code())
                .param("nameBefore", before == null ? null : before.name())
                .param("weightRequiredBefore", before == null ? null : before.weightRequired())
                .param("sharedTrackingNoAllowedBefore", before == null ? null : before.sharedTrackingNoAllowed())
                .param("disabledBefore", before == null ? null : before.disabled())
                .param("code", after.code())
                .param("name", after.name())
                .param("weightRequired", after.weightRequired())
                .param("sharedTrackingNoAllowed", after.sharedTrackingNoAllowed())
                .param("disabled", after.disabled())
                .param("reason", carrierRecord.reason())
                .param("recordedAt", Timestamp.from(carrierRecord.at()))
                .param("recordedBy", carrierRecord.userId())
                .update();
    }

    @Override
    public List<CarrierRecord> findByCarrier(UUID carrierId) {
        return jdbcClient
                .sql(BY_ID)
                .param("carrierId", carrierId)
                .query(CarrierRecordStoreAdapter::toRecord)
                .list();
    }

    private static CarrierRecord toRecord(ResultSet row, int rowNumber) throws SQLException {
        String codeBefore = row.getString("code_before");
        CarrierDetails before = codeBefore == null
                ? null
                : new CarrierDetails(
                        codeBefore,
                        row.getString("name_before"),
                        row.getBoolean("weight_required_before"),
                        row.getBoolean("shared_tracking_no_allowed_before"),
                        row.getBoolean("disabled_before"));
        return new CarrierRecord(
                row.getObject("carrier_id", UUID.class),
                before,
                new CarrierDetails(
                        row.getString("code"),
                        row.getString("name"),
                        row.getBoolean("weight_required"),
                        row.getBoolean("shared_tracking_no_allowed"),
                        row.getBoolean("disabled")),
                row.getString("reason"),
                row.getTimestamp("recorded_at").toInstant(),
                row.getObject("recorded_by", UUID.class));
    }
}

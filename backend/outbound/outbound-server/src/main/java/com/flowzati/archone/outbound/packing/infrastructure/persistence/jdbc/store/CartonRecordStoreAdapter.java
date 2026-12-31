package com.flowzati.archone.outbound.packing.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.packing.application.result.CartonRecordView;
import com.flowzati.archone.outbound.packing.application.store.CartonRecordStore;
import com.flowzati.archone.outbound.packing.domain.enums.CartonRecordType;
import com.flowzati.archone.outbound.packing.domain.valueobject.CartonRecord;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class CartonRecordStoreAdapter implements CartonRecordStore {

    private static final String INSERT = """
      INSERT INTO outbound_carton_records
             (carton_id, type, tracking_no_before, weight_grams_before, tracking_no, weight_grams, recorded_by, reason)
      VALUES (:cartonId, :type, CAST(:trackingNoBefore AS VARCHAR), CAST(:weightGramsBefore AS INTEGER),
              CAST(:trackingNo AS VARCHAR), CAST(:weightGrams AS INTEGER), CAST(:recordedBy AS UUID),
              CAST(:reason AS VARCHAR))
      """;

    private static final String BY_CARTON = """
      SELECT type, recorded_at, tracking_no_before, weight_grams_before, tracking_no, weight_grams, recorded_by, reason
        FROM outbound_carton_records
       WHERE carton_id = ?
       ORDER BY id
      """;

    private final JdbcClient jdbcClient;

    public CartonRecordStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void saveAll(List<CartonRecord> cartonRecords) {
        for (CartonRecord record : cartonRecords) {
            jdbcClient
                    .sql(INSERT)
                    .param("cartonId", record.cartonId())
                    .param("type", record.type().name())
                    .param("trackingNoBefore", record.trackingNoBefore())
                    .param("weightGramsBefore", record.weightGramsBefore())
                    .param("trackingNo", record.trackingNo())
                    .param("weightGrams", record.weightGrams())
                    .param("recordedBy", record.userId())
                    .param("reason", record.reason())
                    .update();
        }
    }

    @Override
    public List<CartonRecordView> findByCartonId(UUID cartonId) {
        return jdbcClient
                .sql(BY_CARTON)
                .param(cartonId)
                .query(CartonRecordStoreAdapter::toView)
                .list();
    }

    private static CartonRecordView toView(ResultSet row, int ignored) throws SQLException {
        return new CartonRecordView(
                CartonRecordType.valueOf(row.getString("type")),
                row.getTimestamp("recorded_at").toInstant(),
                row.getString("tracking_no_before"),
                row.getObject("weight_grams_before", Integer.class),
                row.getString("tracking_no"),
                row.getObject("weight_grams", Integer.class),
                row.getObject("recorded_by", UUID.class),
                row.getString("reason"));
    }
}

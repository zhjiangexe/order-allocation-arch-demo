package com.flowzati.archone.inventory.location.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.inventory.location.application.store.StockLocationRecordStore;
import com.flowzati.archone.inventory.location.domain.valueobject.CodeAndName;
import com.flowzati.archone.inventory.location.domain.valueobject.StockLocationRecord;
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
public class StockLocationRecordStoreAdapter implements StockLocationRecordStore {

    private static final String INSERT = """
      INSERT INTO stock_location_records
          (location_id, code_before, name_before, code, name, reason, recorded_at, recorded_by)
      VALUES (:locationId, CAST(:codeBefore AS VARCHAR), CAST(:nameBefore AS VARCHAR), :code, :name,
              CAST(:reason AS VARCHAR), :recordedAt, CAST(:recordedBy AS UUID))
      """;

    private static final String BY_ID = """
      SELECT location_id, code_before, name_before, code, name, reason, recorded_at, recorded_by
        FROM stock_location_records
       WHERE location_id = :locationId
       ORDER BY id DESC
      """;

    private final JdbcClient jdbcClient;

    public StockLocationRecordStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(StockLocationRecord stockLocationRecord) {
        CodeAndName before = stockLocationRecord.before();
        jdbcClient
                .sql(INSERT)
                .param("locationId", stockLocationRecord.locationId())
                .param("codeBefore", before == null ? null : before.code())
                .param("nameBefore", before == null ? null : before.name())
                .param("code", stockLocationRecord.after().code())
                .param("name", stockLocationRecord.after().name())
                .param("reason", stockLocationRecord.reason())
                .param("recordedAt", Timestamp.from(stockLocationRecord.at()))
                .param("recordedBy", stockLocationRecord.userId())
                .update();
    }

    @Override
    public List<StockLocationRecord> findByLocation(UUID locationId) {
        return jdbcClient
                .sql(BY_ID)
                .param("locationId", locationId)
                .query(StockLocationRecordStoreAdapter::toRecord)
                .list();
    }

    private static StockLocationRecord toRecord(ResultSet row, int rowNumber) throws SQLException {
        String codeBefore = row.getString("code_before");
        return new StockLocationRecord(
                row.getObject("location_id", UUID.class),
                codeBefore == null ? null : new CodeAndName(codeBefore, row.getString("name_before")),
                new CodeAndName(row.getString("code"), row.getString("name")),
                row.getString("reason"),
                row.getTimestamp("recorded_at").toInstant(),
                row.getObject("recorded_by", UUID.class));
    }
}

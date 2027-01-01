package com.flowzati.archone.outbound.putback.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.putback.application.store.PutbackRecordStore;
import com.flowzati.archone.outbound.putback.domain.enums.PutbackRecordType;
import com.flowzati.archone.outbound.putback.domain.valueobject.PutbackRecord;
import java.sql.Timestamp;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PutbackRecordStoreAdapter implements PutbackRecordStore {

    private static final String INSERT = """
      INSERT INTO outbound_putback_records
             (id, pick_task_id, type, quantity, location_id, reason, unscannable_reason, recorded_at, recorded_by)
      VALUES (:id, :pickTaskId, :type, :quantity, CAST(:locationId AS UUID), CAST(:reason AS VARCHAR),
              CAST(:unscannableReason AS VARCHAR), :recordedAt, CAST(:recordedBy AS UUID))
      """;

    private static final String BY_ID = """
      SELECT id, pick_task_id, type, quantity, location_id, reason, unscannable_reason, recorded_at, recorded_by
        FROM outbound_putback_records
       WHERE id = :id
      """;

    private final JdbcClient jdbcClient;

    public PutbackRecordStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(PutbackRecord putbackRecord) {
        jdbcClient
                .sql(INSERT)
                .param("id", putbackRecord.id())
                .param("pickTaskId", putbackRecord.pickTaskId())
                .param("type", putbackRecord.type().name())
                .param("quantity", putbackRecord.quantity())
                .param("locationId", putbackRecord.locationId())
                .param("reason", putbackRecord.reason())
                .param("unscannableReason", putbackRecord.unscannableReason())
                .param("recordedAt", Timestamp.from(putbackRecord.recordedAt()))
                .param("recordedBy", putbackRecord.userId())
                .update();
    }

    @Override
    public Optional<PutbackRecord> findById(UUID recordId) {
        return jdbcClient
                .sql(BY_ID)
                .param("id", recordId)
                .query((row, ignored) -> new PutbackRecord(
                        row.getObject("id", UUID.class),
                        row.getObject("pick_task_id", UUID.class),
                        PutbackRecordType.valueOf(row.getString("type")),
                        row.getInt("quantity"),
                        row.getObject("location_id", UUID.class),
                        row.getString("reason"),
                        row.getString("unscannable_reason"),
                        row.getTimestamp("recorded_at").toInstant(),
                        row.getObject("recorded_by", UUID.class)))
                .optional();
    }
}

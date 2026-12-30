package com.flowzati.archone.fulfillment.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.fulfillment.application.enums.CancellationRecordType;
import com.flowzati.archone.fulfillment.application.result.CancellationRecordView;
import com.flowzati.archone.fulfillment.application.state.CancellationRecord;
import com.flowzati.archone.fulfillment.application.store.CancellationRecordStore;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class CancellationRecordStoreAdapter implements CancellationRecordStore {

    private static final String INSERT = """
      INSERT INTO order_cancellation_records (order_id, cancellation_request_id, type, reason, recorded_by)
      VALUES (:orderId, :cancellationRequestId, :type, CAST(:reason AS VARCHAR), CAST(:recordedBy AS UUID))
      ON CONFLICT (cancellation_request_id, type) DO NOTHING
      """;

    private static final String BY_ORDER = """
      SELECT type, recorded_at, recorded_by, reason
        FROM order_cancellation_records
       WHERE order_id = ?
       ORDER BY id
      """;

    private final JdbcClient jdbcClient;

    public CancellationRecordStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public void save(CancellationRecord cancellationRecord) {
        jdbcClient
                .sql(INSERT)
                .param("orderId", cancellationRecord.orderId())
                .param("cancellationRequestId", cancellationRecord.cancellationRequestId())
                .param("type", cancellationRecord.type().name())
                .param("reason", cancellationRecord.reason())
                .param("recordedBy", cancellationRecord.userId())
                .update();
    }

    @Override
    public List<CancellationRecordView> findByOrderId(UUID orderId) {
        return jdbcClient
                .sql(BY_ORDER)
                .param(orderId)
                .query(CancellationRecordStoreAdapter::toView)
                .list();
    }

    private static CancellationRecordView toView(ResultSet row, int ignored) throws SQLException {
        return new CancellationRecordView(
                CancellationRecordType.valueOf(row.getString("type")),
                row.getTimestamp("recorded_at").toInstant(),
                row.getObject("recorded_by", UUID.class),
                row.getString("reason"));
    }
}

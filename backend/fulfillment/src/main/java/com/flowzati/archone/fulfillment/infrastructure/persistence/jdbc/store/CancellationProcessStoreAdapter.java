package com.flowzati.archone.fulfillment.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.fulfillment.application.enums.CancellationProcessState;
import com.flowzati.archone.fulfillment.application.enums.OrderingCancellationOutcome;
import com.flowzati.archone.fulfillment.application.enums.OutboundCancellationOutcome;
import com.flowzati.archone.fulfillment.application.state.CancellationProcess;
import com.flowzati.archone.fulfillment.application.store.CancellationProcessStore;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class CancellationProcessStoreAdapter implements CancellationProcessStore {

    private static final String SELECT = "SELECT request_id, order_id, requested_at, reason, state, "
            + "outbound_outcome, ordering_outcome "
            + "FROM cancellation_processes WHERE request_id = ?";

    private final JdbcClient jdbcClient;

    public CancellationProcessStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<CancellationProcess> find(UUID requestId) {
        return jdbcClient
                .sql(SELECT)
                .param(requestId)
                .query(CancellationProcessStoreAdapter::map)
                .optional();
    }

    @Override
    public Optional<CancellationProcess> lock(UUID requestId) {
        return jdbcClient
                .sql(SELECT + " FOR UPDATE")
                .param(requestId)
                .query(CancellationProcessStoreAdapter::map)
                .optional();
    }

    @Override
    public boolean insert(CancellationProcess process) {
        return jdbcClient
                        .sql("INSERT INTO cancellation_processes "
                                + "(request_id, order_id, requested_at, reason, state) "
                                + "VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING")
                        .params(
                                process.requestId(),
                                process.orderId(),
                                Timestamp.from(process.requestedAt()),
                                process.reason(),
                                process.state().name())
                        .update()
                == 1;
    }

    @Override
    public void recordOutboundOutcome(
            UUID requestId, CancellationProcessState next, OutboundCancellationOutcome outcome) {
        int changed = jdbcClient
                .sql("UPDATE cancellation_processes "
                        + "SET state = ?, outbound_outcome = ?, updated_at = CURRENT_TIMESTAMP "
                        + "WHERE request_id = ? AND state = 'WAITING_OUTBOUND' AND outbound_outcome IS NULL")
                .params(next.name(), outcome.name(), requestId)
                .update();
        if (changed != 1) {
            throw new IllegalStateException("Cancellation Outbound outcome changed unexpectedly: " + requestId);
        }
    }

    @Override
    public void recordOrderingOutcome(
            UUID requestId, CancellationProcessState next, OrderingCancellationOutcome outcome) {
        int changed = jdbcClient
                .sql("UPDATE cancellation_processes "
                        + "SET state = ?, ordering_outcome = ?, updated_at = CURRENT_TIMESTAMP "
                        + "WHERE request_id = ? AND state = 'WAITING_ORDERING' AND ordering_outcome IS NULL")
                .params(next.name(), outcome.name(), requestId)
                .update();
        if (changed != 1) {
            throw new IllegalStateException("Cancellation Ordering outcome changed unexpectedly: " + requestId);
        }
    }

    private static CancellationProcess map(ResultSet row, int ignored) throws SQLException {
        return new CancellationProcess(
                row.getObject("request_id", UUID.class),
                row.getObject("order_id", UUID.class),
                row.getTimestamp("requested_at").toInstant(),
                row.getString("reason"),
                CancellationProcessState.valueOf(row.getString("state")),
                row.getString("outbound_outcome") == null
                        ? null
                        : OutboundCancellationOutcome.valueOf(row.getString("outbound_outcome")),
                row.getString("ordering_outcome") == null
                        ? null
                        : OrderingCancellationOutcome.valueOf(row.getString("ordering_outcome")));
    }
}

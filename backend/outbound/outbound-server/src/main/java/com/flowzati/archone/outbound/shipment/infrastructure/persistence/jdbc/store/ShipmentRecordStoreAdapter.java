package com.flowzati.archone.outbound.shipment.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.shipment.application.result.ShipmentRecordView;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ShipmentRecordStoreAdapter implements ShipmentRecordStore {

    private static final String INSERT = """
      INSERT INTO outbound_shipment_records (shipment_id, type, cancellation_request_id, recorded_by, reason)
      VALUES (:shipmentId, :type, CAST(:cancellationRequestId AS UUID), CAST(:recordedBy AS UUID),
              CAST(:reason AS VARCHAR))
      """;

    private static final String BY_ORDER = """
      SELECT record.type, record.recorded_at, record.recorded_by, record.reason
        FROM outbound_shipment_records record
        JOIN outbound_shipments shipment ON shipment.id = record.shipment_id
       WHERE shipment.order_id = ?
       ORDER BY record.id
      """;

    private final JdbcClient jdbcClient;

    public ShipmentRecordStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(ShipmentRecord shipmentRecord) {
        jdbcClient
                .sql(INSERT)
                .param("shipmentId", shipmentRecord.shipmentId())
                .param("type", shipmentRecord.type().name())
                .param("cancellationRequestId", shipmentRecord.cancellationRequestId())
                .param("recordedBy", shipmentRecord.userId())
                .param("reason", shipmentRecord.reason())
                .update();
    }

    @Override
    public List<ShipmentRecordView> findByOrderId(UUID orderId) {
        return jdbcClient
                .sql(BY_ORDER)
                .param(orderId)
                .query(ShipmentRecordStoreAdapter::toView)
                .list();
    }

    private static ShipmentRecordView toView(ResultSet row, int ignored) throws SQLException {
        return new ShipmentRecordView(
                ShipmentRecordType.valueOf(row.getString("type")),
                row.getTimestamp("recorded_at").toInstant(),
                row.getObject("recorded_by", UUID.class),
                row.getString("reason"));
    }
}

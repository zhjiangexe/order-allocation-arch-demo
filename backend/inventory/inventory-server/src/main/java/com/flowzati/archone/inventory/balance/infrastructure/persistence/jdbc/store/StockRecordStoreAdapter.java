package com.flowzati.archone.inventory.balance.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.inventory.balance.application.store.StockRecordStore;
import com.flowzati.archone.inventory.balance.domain.enums.StockRecordType;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecord;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecordChange;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class StockRecordStoreAdapter implements StockRecordStore {

    private static final String INSERT_RECORD = """
      INSERT INTO stock_records (
          type, reference_id, owner_id, facility_id, inbound_order_id, reason, recorded_at, recorded_by)
      VALUES (:type, :referenceId, :ownerId,
              (SELECT facility_id FROM stock_locations WHERE id = :locationId),
              CAST(:inboundOrderId AS UUID), CAST(:reason AS VARCHAR), :recordedAt, CAST(:recordedBy AS UUID))
      RETURNING id
      """;

    private static final String INSERT_CHANGE = """
      INSERT INTO stock_record_changes (record_id, stock_quant_id, on_hand_before, on_hand_after)
      VALUES (:recordId, :stockQuantId, :onHandBefore, :onHandAfter)
      """;

    private static final String SELECT = """
      SELECT record.id, record.type, record.reference_id, record.owner_id, record.inbound_order_id,
             record.reason, record.recorded_at, record.recorded_by,
             change.stock_quant_id, change.on_hand_before, change.on_hand_after,
             quant.location_id, quant.sku_code, quant.in_date, quant.expiry_date
        FROM (%s) record
        JOIN stock_record_changes change ON change.record_id = record.id
        JOIN stock_quants quant ON quant.id = change.stock_quant_id
       ORDER BY record.id DESC, change.id
      """;

    private static final String BY_REFERENCE =
            SELECT.formatted("SELECT * FROM stock_records WHERE reference_id = :referenceId");

    private static final String RECENT = SELECT.formatted(
            "SELECT * FROM stock_records WHERE facility_id = :facilityId ORDER BY id DESC LIMIT :limit");

    private static final String RECENT_OF_OWNERS =
            SELECT.formatted("SELECT * FROM stock_records WHERE facility_id = :facilityId AND owner_id IN (:ownerIds)"
                    + " ORDER BY id DESC LIMIT :limit");

    private final JdbcClient jdbcClient;

    public StockRecordStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(StockRecord stockRecord) {
        long recordId = jdbcClient
                .sql(INSERT_RECORD)
                .param("type", stockRecord.type().name())
                .param("referenceId", stockRecord.referenceId())
                .param("ownerId", stockRecord.ownerId())
                .param("locationId", stockRecord.changes().getFirst().locationId())
                .param("inboundOrderId", stockRecord.inboundOrderId())
                .param("reason", stockRecord.reason())
                .param("recordedAt", Timestamp.from(stockRecord.at()))
                .param("recordedBy", stockRecord.userId())
                .query(Long.class)
                .single();
        for (StockRecordChange change : stockRecord.changes()) {
            jdbcClient
                    .sql(INSERT_CHANGE)
                    .param("recordId", recordId)
                    .param("stockQuantId", change.stockQuantId())
                    .param("onHandBefore", change.onHandBefore())
                    .param("onHandAfter", change.onHandAfter())
                    .update();
        }
    }

    @Override
    public Optional<StockRecord> findByReferenceId(UUID referenceId) {
        return records(jdbcClient.sql(BY_REFERENCE).param("referenceId", referenceId)).stream()
                .findFirst();
    }

    @Override
    public List<StockRecord> findRecent(AccessibleOwners owners, UUID facilityId, int limit) {
        if (owners.unrestricted()) {
            return records(
                    jdbcClient.sql(RECENT).param("facilityId", facilityId).param("limit", limit));
        }
        if (owners.ownerIds().isEmpty()) {
            return List.of();
        }
        return records(jdbcClient
                .sql(RECENT_OF_OWNERS)
                .param("facilityId", facilityId)
                .param("ownerIds", owners.ownerIds())
                .param("limit", limit));
    }

    private static List<StockRecord> records(JdbcClient.StatementSpec statement) {
        Map<Long, StockRecord> recordsById = new LinkedHashMap<>();
        statement.query(row -> {
            StockRecord read = toRecord(row);
            recordsById.merge(row.getLong("id"), read, StockRecordStoreAdapter::withChangesOf);
        });
        return List.copyOf(recordsById.values());
    }

    private static StockRecord withChangesOf(StockRecord existing, StockRecord next) {
        List<StockRecordChange> changes = new ArrayList<>(existing.changes());
        changes.addAll(next.changes());
        return new StockRecord(
                existing.type(),
                existing.referenceId(),
                existing.ownerId(),
                existing.inboundOrderId(),
                changes,
                existing.reason(),
                existing.at(),
                existing.userId());
    }

    private static StockRecord toRecord(ResultSet row) throws SQLException {
        return new StockRecord(
                StockRecordType.valueOf(row.getString("type")),
                row.getObject("reference_id", UUID.class),
                row.getObject("owner_id", UUID.class),
                row.getObject("inbound_order_id", UUID.class),
                List.of(new StockRecordChange(
                        row.getObject("stock_quant_id", UUID.class),
                        row.getObject("location_id", UUID.class),
                        row.getString("sku_code"),
                        row.getObject("in_date", LocalDate.class),
                        row.getObject("expiry_date", LocalDate.class),
                        row.getInt("on_hand_before"),
                        row.getInt("on_hand_after"))),
                row.getString("reason"),
                row.getTimestamp("recorded_at").toInstant(),
                row.getObject("recorded_by", UUID.class));
    }
}

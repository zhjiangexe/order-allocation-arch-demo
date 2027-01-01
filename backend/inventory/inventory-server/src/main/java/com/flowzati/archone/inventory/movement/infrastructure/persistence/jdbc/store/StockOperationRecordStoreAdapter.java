package com.flowzati.archone.inventory.movement.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.inventory.movement.application.result.StockOperationRecordView;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class StockOperationRecordStoreAdapter implements StockOperationRecordStore {

    private static final String INSERT_RECORD = """
      INSERT INTO stock_operation_records (stock_operation_id, type, recorded_by)
      VALUES (:stockOperationId, :type, :userId)
      RETURNING id
      """;

    private static final String INSERT_LINE = """
      INSERT INTO stock_operation_record_lines (record_id, stock_quant_id, quantity)
      VALUES (:recordId, :stockQuantId, :quantity)
      """;

    // 同一儲位的不同批次合成一行；要看批次時，資料庫裡仍有每一列庫存的明細。
    private static final String BY_SOURCE = """
      SELECT record.id, record.type, record.recorded_at, record.recorded_by, quant.location_id, quant.sku_code,
             SUM(line.quantity) AS quantity
        FROM stock_operations operation
        JOIN stock_operation_records record ON record.stock_operation_id = operation.id
        LEFT JOIN stock_operation_record_lines line ON line.record_id = record.id
        LEFT JOIN stock_quants quant ON quant.id = line.stock_quant_id
       WHERE operation.source_type = :sourceType
         AND operation.source_id = :sourceId
         AND operation.allocation_unit_key = :allocationUnitKey
       GROUP BY record.id, record.type, record.recorded_at, record.recorded_by, quant.location_id, quant.sku_code
       ORDER BY record.id, MIN(line.id)
      """;

    private final JdbcClient jdbcClient;

    public StockOperationRecordStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(StockOperationRecord stockOperationRecord) {
        long recordId = jdbcClient
                .sql(INSERT_RECORD)
                .param("stockOperationId", stockOperationRecord.stockOperationId())
                .param("type", stockOperationRecord.type().name())
                .param("userId", stockOperationRecord.userId())
                .query(Long.class)
                .single();
        for (StockOperationRecord.Line line : stockOperationRecord.lines()) {
            jdbcClient
                    .sql(INSERT_LINE)
                    .param("recordId", recordId)
                    .param("stockQuantId", line.stockQuantId())
                    .param("quantity", line.quantity())
                    .update();
        }
    }

    @Override
    public List<StockOperationRecordView> findBySource(StockOperationSource source) {
        Map<Long, StockOperationRecordView> recordsById = new LinkedHashMap<>();
        jdbcClient
                .sql(BY_SOURCE)
                .param("sourceType", source.sourceType().name())
                .param("sourceId", source.sourceId())
                .param("allocationUnitKey", source.allocationUnitKey())
                .query(row -> {
                    recordsById.merge(row.getLong("id"), toView(row), StockOperationRecordStoreAdapter::withLinesOf);
                });
        return List.copyOf(recordsById.values());
    }

    private static StockOperationRecordView withLinesOf(
            StockOperationRecordView existing, StockOperationRecordView next) {
        List<StockOperationRecordView.Line> lines = new ArrayList<>(existing.lines());
        lines.addAll(next.lines());
        return new StockOperationRecordView(existing.type(), existing.at(), existing.userId(), lines);
    }

    private static StockOperationRecordView toView(ResultSet row) throws SQLException {
        UUID locationId = row.getObject("location_id", UUID.class);
        return new StockOperationRecordView(
                StockOperationRecordType.valueOf(row.getString("type")),
                row.getTimestamp("recorded_at").toInstant(),
                row.getObject("recorded_by", UUID.class),
                locationId == null
                        ? List.of()
                        : List.of(new StockOperationRecordView.Line(
                                locationId, row.getString("sku_code"), row.getInt("quantity"))));
    }
}

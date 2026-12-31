package com.flowzati.archone.logisticsdata.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.logisticsdata.application.store.ProductRecordStore;
import com.flowzati.archone.logisticsdata.domain.enums.ProductRecordType;
import com.flowzati.archone.logisticsdata.domain.enums.RecordedField;
import com.flowzati.archone.logisticsdata.domain.valueobject.ProductRecord;
import com.flowzati.archone.logisticsdata.domain.valueobject.RecordedChange;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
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
public class ProductRecordStoreAdapter implements ProductRecordStore {

    private static final String INSERT_RECORD = """
      INSERT INTO product_records (product_id, type, sku_code, reason, recorded_at, recorded_by)
      VALUES (:productId, :type, CAST(:skuCode AS VARCHAR), CAST(:reason AS VARCHAR), :recordedAt,
              CAST(:recordedBy AS UUID))
      RETURNING id
      """;

    private static final String INSERT_CHANGE = """
      INSERT INTO product_record_changes (record_id, field, value_before, value_after)
      VALUES (:recordId, :field, CAST(:before AS VARCHAR), CAST(:after AS VARCHAR))
      """;

    private static final String BY_PRODUCT = """
      SELECT record.id, record.type, record.sku_code, record.reason, record.recorded_at, record.recorded_by,
             change.field, change.value_before, change.value_after
        FROM product_records record
        JOIN product_record_changes change ON change.record_id = record.id
       WHERE record.product_id = :productId
       ORDER BY record.id DESC, change.id
      """;

    private final JdbcClient jdbcClient;

    public ProductRecordStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(UUID productId, ProductRecord productRecord) {
        long recordId = jdbcClient
                .sql(INSERT_RECORD)
                .param("productId", productId)
                .param("type", productRecord.type().name())
                .param("skuCode", productRecord.skuCode())
                .param("reason", productRecord.reason())
                .param("recordedAt", Timestamp.from(productRecord.at()))
                .param("recordedBy", productRecord.userId())
                .query(Long.class)
                .single();
        for (RecordedChange change : productRecord.changes()) {
            jdbcClient
                    .sql(INSERT_CHANGE)
                    .param("recordId", recordId)
                    .param("field", change.field().name())
                    .param("before", change.before())
                    .param("after", change.after())
                    .update();
        }
    }

    @Override
    public List<ProductRecord> findByProduct(UUID productId) {
        Map<Long, ProductRecord> recordsById = new LinkedHashMap<>();
        jdbcClient.sql(BY_PRODUCT).param("productId", productId).query(row -> {
            recordsById.merge(row.getLong("id"), toRecord(row), ProductRecordStoreAdapter::withChangesOf);
        });
        return List.copyOf(recordsById.values());
    }

    private static ProductRecord withChangesOf(ProductRecord existing, ProductRecord next) {
        List<RecordedChange> changes = new ArrayList<>(existing.changes());
        changes.addAll(next.changes());
        return new ProductRecord(
                existing.type(), existing.skuCode(), changes, existing.reason(), existing.at(), existing.userId());
    }

    private static ProductRecord toRecord(ResultSet row) throws SQLException {
        return new ProductRecord(
                ProductRecordType.valueOf(row.getString("type")),
                row.getString("sku_code"),
                List.of(new RecordedChange(
                        RecordedField.valueOf(row.getString("field")),
                        row.getString("value_before"),
                        row.getString("value_after"))),
                row.getString("reason"),
                row.getTimestamp("recorded_at").toInstant(),
                row.getObject("recorded_by", UUID.class));
    }
}

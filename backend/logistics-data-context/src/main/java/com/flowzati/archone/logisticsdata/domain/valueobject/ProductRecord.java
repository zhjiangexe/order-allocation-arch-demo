package com.flowzati.archone.logisticsdata.domain.valueobject;

import com.flowzati.archone.logisticsdata.domain.enums.ProductRecordType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 商品上發生過的一次新增或修改，只新增、不修改。
 *
 * @param skuCode 與某個規格有關時才有值
 * @param reason 修改時必填，新增時沒有
 * @param userId 操作的人；沒有登入功能的部署為 {@code null}
 */
public record ProductRecord(
        ProductRecordType type, String skuCode, List<RecordedChange> changes, String reason, Instant at, UUID userId) {

    public ProductRecord {
        if (type == null || at == null) {
            throw new IllegalArgumentException("Product record requires a type and a time");
        }
        changes = List.copyOf(changes);
        if (changes.isEmpty()) {
            throw new IllegalArgumentException("Product record requires at least one change");
        }
        boolean updated = type == ProductRecordType.PRODUCT_UPDATED || type == ProductRecordType.SKU_UPDATED;
        if (updated && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A product update requires a reason");
        }
    }

    public static ProductRecord productCreated(List<RecordedChange> changes, Instant at, UUID userId) {
        return new ProductRecord(ProductRecordType.PRODUCT_CREATED, null, changes, null, at, userId);
    }

    public static ProductRecord productUpdated(List<RecordedChange> changes, String reason, Instant at, UUID userId) {
        return new ProductRecord(ProductRecordType.PRODUCT_UPDATED, null, changes, reason, at, userId);
    }

    public static ProductRecord skuAdded(String skuCode, List<RecordedChange> changes, Instant at, UUID userId) {
        return new ProductRecord(ProductRecordType.SKU_ADDED, skuCode, changes, null, at, userId);
    }

    public static ProductRecord skuUpdated(
            String skuCode, List<RecordedChange> changes, String reason, Instant at, UUID userId) {
        return new ProductRecord(ProductRecordType.SKU_UPDATED, skuCode, changes, reason, at, userId);
    }
}

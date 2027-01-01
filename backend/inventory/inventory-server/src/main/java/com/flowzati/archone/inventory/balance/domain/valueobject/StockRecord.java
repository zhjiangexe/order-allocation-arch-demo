package com.flowzati.archone.inventory.balance.domain.valueobject;

import com.flowzati.archone.inventory.balance.domain.enums.StockRecordType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 一次改變現有數量的動作。只新增；記錯時再更正一次，不改舊的。
 *
 * @param referenceId 收貨、出貨作業單、放回、複查那次數量或更正的編號
 * @param inboundOrderId 由哪張入庫單上架；其他動作為 {@code null}
 * @param reason 更正的原因，或複查時寫的說明；其他動作為 {@code null}
 * @param userId 操作的人；系統自動執行或沒有登入功能的部署為 {@code null}
 */
public record StockRecord(
        StockRecordType type,
        UUID referenceId,
        UUID ownerId,
        UUID inboundOrderId,
        List<StockRecordChange> changes,
        String reason,
        Instant at,
        UUID userId) {

    public StockRecord {
        if (type == null || referenceId == null || ownerId == null || at == null) {
            throw new IllegalArgumentException("Stock record type, reference, owner and time are required");
        }
        changes = List.copyOf(changes);
        if (changes.isEmpty()) {
            throw new IllegalArgumentException("A stock record must contain at least one change");
        }
    }

    public static StockRecord received(
            UUID receiptId,
            UUID ownerId,
            UUID inboundOrderId,
            List<StockRecordChange> changes,
            Instant at,
            UUID userId) {
        return new StockRecord(StockRecordType.RECEIVED, receiptId, ownerId, inboundOrderId, changes, null, at, userId);
    }

    public static StockRecord shipped(
            UUID stockOperationId, UUID ownerId, List<StockRecordChange> changes, Instant at) {
        return new StockRecord(StockRecordType.SHIPPED, stockOperationId, ownerId, null, changes, null, at, null);
    }

    public static StockRecord putBack(
            UUID putbackId, UUID ownerId, List<StockRecordChange> changes, Instant at, UUID userId) {
        return new StockRecord(StockRecordType.PUT_BACK, putbackId, ownerId, null, changes, null, at, userId);
    }

    public static StockRecord recounted(
            UUID countId, UUID ownerId, List<StockRecordChange> changes, String note, Instant at, UUID userId) {
        return new StockRecord(StockRecordType.RECOUNTED, countId, ownerId, null, changes, note, at, userId);
    }

    public static StockRecord corrected(
            StockRecordType type,
            UUID correctionId,
            UUID ownerId,
            List<StockRecordChange> changes,
            String reason,
            Instant at,
            UUID userId) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A stock correction requires a reason");
        }
        return new StockRecord(type, correctionId, ownerId, null, changes, reason, at, userId);
    }
}

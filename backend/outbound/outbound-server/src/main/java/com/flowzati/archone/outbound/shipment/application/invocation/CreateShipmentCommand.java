package com.flowzati.archone.outbound.shipment.application.invocation;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 由已保留的 stock-operation snapshot 映射而來，不要求 Outbound 直接讀 Inventory repository。
 *
 * <p>Inventory 以 {@code OrderStockReservedIntegrationEvent} 提供完整的保留內容；
 * Event-driven Outbound 與 Temporal workflow 共用相同的事實。
 * Outbound adapter 只做 contract → command 映射，不跨 bounded context 查詢 repository。
 *
 * <p>TODO(order-promising)：未來若 Wave 確實要依 service level、配送區或承諾時窗分組，上游還要
 * 補 {@code serviceLevelCode}／destination grouping facts；本批不先加入沒有演算法使用的空欄位。
 */
public record CreateShipmentCommand(
        /** 由 Outbound 產生的內部識別；跨重送的 business idempotency 由 stockOperationId 保證。 */
        UUID shipmentId,
        /** Inventory StockOperation ID，是跨 context 唯一共享的 operation-group identity。 */
        UUID stockOperationId,
        UUID orderId,
        /** 由保留內容提供。 */
        UUID ownerId,
        /** 由保留內容提供履約 Facility。 */
        UUID facilityId,
        /**
         * 每筆 move 一行；只通知 orderId 無法產生 Outbound work。
         */
        List<MovementLine> lines,
        /** 由訂單承諾結果提供最晚離倉時間；可以已逾期，Outbound 仍須建單並讓 planner 看見。 */
        Instant dispatchBy,
        /** 上游明確提供的 0..100 release priority，不由 Outbound 反推。 */
        int releasePriority,
        /** 使用第一次保留的時間；退回等待後重新保留不會改變它。 */
        Instant createdAt) {

    public CreateShipmentCommand {
        if (shipmentId == null
                || stockOperationId == null
                || orderId == null
                || ownerId == null
                || facilityId == null) {
            throw new IllegalArgumentException("Create shipment requires all business IDs");
        }
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("Create shipment requires moves");
        }
        lines = List.copyOf(lines);
        Set<UUID> moveIds = new HashSet<>();
        if (lines.stream().anyMatch(line -> line == null || !moveIds.add(line.moveId()))) {
            throw new IllegalArgumentException("Create shipment requires one non-null line per move");
        }
        if (createdAt == null || dispatchBy == null) {
            throw new IllegalArgumentException("Create shipment requires creation time and dispatch deadline");
        }
        if (releasePriority < 0 || releasePriority > 100) {
            throw new IllegalArgumentException("Release priority must be between 0 and 100");
        }
    }
}

package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 建立一個或多個內容相同的箱子，例如每箱 12 件、共 80 箱。
 *
 * @param requestId 這一次建箱的編號；同一個編號重送不會再建一次
 * @param cartonCount 要建幾箱
 * @param lines 每一箱裝什麼
 * @param trackingNo 物流單號；之後再填時為 {@code null}
 * @param weightGrams 每一箱的重量；之後再填時為 {@code null}
 * @param userId 裝箱的人；系統或沒有登入功能的部署是 {@code null}
 */
public record PackCartonsCommand(
        UUID shipmentId,
        AccessibleOwners owners,
        UUID userId,
        UUID requestId,
        int cartonCount,
        List<Line> lines,
        String trackingNo,
        Integer weightGrams,
        Instant packedAt) {

    /** 一次最多建立的箱數。 */
    public static final int MAX_CARTON_COUNT = 200;

    public PackCartonsCommand {
        if (shipmentId == null || owners == null || requestId == null || packedAt == null) {
            throw new IllegalArgumentException(
                    "Packing cartons requires a shipment, the caller's owners, a request ID and a time");
        }
        if (cartonCount < 1 || cartonCount > MAX_CARTON_COUNT) {
            throw new IllegalArgumentException("Carton count must be between 1 and " + MAX_CARTON_COUNT);
        }
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("A carton requires contents");
        }
        lines = List.copyOf(lines);
    }

    public record Line(String skuCode, int quantity) {}
}

package com.flowzati.archone.inventory.allocation.application.invocation;

import java.util.UUID;

/**
 * 出貨單已放行，請決定從哪些儲位拿貨。
 *
 * @param releaseId 這一次放行的識別碼，由要求的一方提供並原樣帶回結果；Inventory 不解讀它。沒有提供時為 {@code null}
 */
public record AssignStockLocationsCommand(UUID stockOperationId, UUID releaseId) {

    public AssignStockLocationsCommand {
        if (stockOperationId == null) {
            throw new IllegalArgumentException("Stock operation ID is required");
        }
    }
}

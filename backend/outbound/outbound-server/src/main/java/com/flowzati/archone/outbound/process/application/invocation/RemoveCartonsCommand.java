package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.List;
import java.util.UUID;

/**
 * 包裝時拿掉一個或多個箱子，要寫原因。
 *
 * @param userId 移除的人；沒有登入功能的部署是 {@code null}
 */
public record RemoveCartonsCommand(
        UUID shipmentId, AccessibleOwners owners, UUID userId, List<UUID> cartonIds, String reason) {

    public RemoveCartonsCommand {
        if (shipmentId == null || owners == null) {
            throw new IllegalArgumentException("Removing cartons requires a shipment and the caller's owners");
        }
        if (cartonIds == null || cartonIds.isEmpty()) {
            throw new IllegalArgumentException("Choose at least one carton to remove");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required to remove a carton");
        }
        cartonIds = List.copyOf(cartonIds);
    }
}

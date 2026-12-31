package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

/**
 * 改一個箱子的物流單號與重量；兩個值都要送，空的代表清掉。
 *
 * @param userId 修改的人；沒有登入功能的部署是 {@code null}
 */
public record ChangeCartonShippingDetailsCommand(
        UUID shipmentId, UUID cartonId, AccessibleOwners owners, UUID userId, String trackingNo, Integer weightGrams) {

    public ChangeCartonShippingDetailsCommand {
        if (shipmentId == null || cartonId == null || owners == null) {
            throw new IllegalArgumentException(
                    "Changing carton shipping details requires a shipment, a carton and the caller's owners");
        }
    }
}

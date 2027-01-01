package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.outbound.putback.domain.valueobject.FoundGoods;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** @param foundGoods 每一筆揀走的貨各找到幾件，要一次說完整張單 */
public record ConfirmGoodsFoundCommand(
        UUID putbackWorkId, AccessibleOwners owners, UUID userId, List<FoundGoods> foundGoods, Instant foundAt) {

    public ConfirmGoodsFoundCommand {
        foundGoods = List.copyOf(foundGoods);
    }
}

package com.flowzati.archone.outbound.process.application.store;

import com.flowzati.archone.outbound.process.application.result.ShortDatedGoods;
import com.flowzati.archone.outbound.process.application.result.ShortDatedShipment;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * 出貨單上不夠新鮮的貨：效期早於「今天 + 出貨時至少要剩的天數」。
 *
 * <p>準時出的單在配貨時就已經保證夠新鮮，只有過了出貨期限還沒出的單才會發生。
 */
public interface ShortDatedGoodsStore {

    /** 這張單已經揀好、貨主還沒同意照出的；沒有時為空。 */
    List<ShortDatedGoods> findAwaitingOwner(UUID shipmentId, LocalDate today);

    /** 這個貨主全部在等他決定的出貨單，出貨期限早的排前面。 */
    List<ShortDatedShipment> findShipmentsAwaitingOwner(UUID ownerId, LocalDate today);

    /** 已放行、還沒開始揀，但指定的那一批已經過期或不夠新鮮的出貨單。 */
    List<UUID> findUnstartedShipments(LocalDate today, int limit);

    /** 記下貨主同意照出的貨；必須與出貨單的操作紀錄在同一個交易內。 */
    void saveAcceptance(UUID shipmentId, List<ShortDatedGoods> goods, UUID acceptedBy, Instant acceptedAt);
}

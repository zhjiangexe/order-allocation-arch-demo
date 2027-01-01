package com.flowzati.archone.inventory.movement.application.store;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.inventory.movement.application.result.OpenRecount;
import com.flowzati.archone.inventory.movement.application.result.RecountProduct;
import com.flowzati.archone.inventory.movement.application.result.ShelfStock;
import com.flowzati.archone.inventory.movement.application.result.StockRecountView;
import com.flowzati.archone.inventory.movement.domain.valueobject.RecountReport;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockCount;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 等複查的儲位：還沒複查完之前，那一格的那個商品不能配給任何訂單。 */
public interface StockRecountStore {

    /**
     * 要求複查一格裡的一個商品；已經在等複查時沿用同一筆，只多記一次回報。呼叫端必須先鎖住這個商品的庫存。
     *
     * @return 複查的識別碼
     */
    UUID open(UUID ownerId, UUID locationId, String skuCode, RecountReport report);

    Optional<OpenRecount> findOpen(UUID recountId);

    /** 這一格的這個商品是否已經數完、正在等別人確認。 */
    boolean isAwaitingConfirmation(UUID ownerId, UUID locationId, String skuCode);

    /** 這一次複查已經數完、正在等別人確認的結果。 */
    Optional<StockCount> findAwaiting(UUID recountId);

    void close(UUID recountId, Instant closedAt);

    Optional<StockCount> findCount(UUID countId);

    /** 新增，或記下別人的決定；數到的內容不會再改。 */
    void saveCount(StockCount count);

    /** 這個人從某個時間起，自己確認過的差額合計。 */
    int sumSelfConfirmedDifference(UUID userId, Instant since);

    RecountProduct findProduct(UUID ownerId, String skuCode);

    ShelfStock findShelfStock(UUID ownerId, UUID locationId, String skuCode);

    /** 還沒複查完的全部（等最久的在前），加上最近完成的 {@code closedLimit} 筆。 */
    List<StockRecountView> findInFacility(AccessibleOwners owners, UUID facilityId, int closedLimit);
}

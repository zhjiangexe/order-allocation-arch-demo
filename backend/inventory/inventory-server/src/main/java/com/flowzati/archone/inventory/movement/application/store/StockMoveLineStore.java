package com.flowzati.archone.inventory.movement.application.store;

import com.flowzati.archone.inventory.movement.domain.entity.StockMoveLine;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Reservation 對已承諾 Stock Move 明細的唯一持久化邊界。
 *
 * <p>Move Line 沒有獨立於 Stock Move 的生命週期：assignment 整批建立，unreserve 整批刪除。
 * 揀貨時缺貨是唯一會改數量的情況：以同一個 ID 再存一次，全部都缺就刪除。
 */
public interface StockMoveLineStore {

    List<StockMoveLine> findByMoveIds(Collection<UUID> stockMoveIds);

    void saveAll(Collection<StockMoveLine> stockMoveLines);

    void deleteByMoveIds(Collection<UUID> stockMoveIds);

    /** 揀貨時整筆都拿不到的明細。 */
    void deleteByIds(Collection<UUID> stockMoveLineIds);
}

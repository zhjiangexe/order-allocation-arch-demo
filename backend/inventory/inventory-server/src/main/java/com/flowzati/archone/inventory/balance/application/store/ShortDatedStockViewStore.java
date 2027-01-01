package com.flowzati.archone.inventory.balance.application.store;

import com.flowzati.archone.inventory.balance.application.result.ShortDatedStockView;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** 快到期的貨，供貨主與倉庫查看。 */
public interface ShortDatedStockViewStore {

    /** 到 {@code day} 那天出貨就會低於商品設定的貨，包含已過期的；先到期的排前面。 */
    List<ShortDatedStockView> findShortDatedOn(UUID ownerId, LocalDate day);
}

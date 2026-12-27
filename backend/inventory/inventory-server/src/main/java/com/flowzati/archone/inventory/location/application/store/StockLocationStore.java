package com.flowzati.archone.inventory.location.application.store;

import com.flowzati.archone.inventory.location.domain.entity.StockLocation;
import java.util.Optional;
import java.util.UUID;

/** Application-owned data-access boundary for canonical stock locations. */
public interface StockLocationStore {

    Optional<StockLocation> findById(UUID locationId);

    /** 更正與盤點時，多出或少掉的數量的另一端。 */
    Optional<StockLocation> findInventoryAdjustment();

    void save(StockLocation location);
}

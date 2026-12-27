package com.flowzati.archone.inventory.location.application.store;

import com.flowzati.archone.inventory.location.domain.entity.StockLocation;
import com.flowzati.archone.inventory.location.domain.enums.LocationUsageType;
import java.util.Optional;
import java.util.UUID;

/** Application-owned data-access boundary for canonical stock locations. */
public interface StockLocationStore {

    Optional<StockLocation> findById(UUID locationId);

    /** 鎖住這個儲位，直到交易結束。 */
    Optional<StockLocation> findByIdForUpdate(UUID locationId);

    /** 同一座倉庫內的儲位代碼不重複。 */
    Optional<StockLocation> findByCode(UUID facilityId, String code);

    /** 不屬於任何倉庫的搬運另一端：供應商、客戶或盤點調整。 */
    Optional<StockLocation> findVirtual(LocationUsageType usage);

    void save(StockLocation location);
}

package com.flowzati.archone.inventory.movement.application.store;

import com.flowzati.archone.inventory.movement.domain.enums.PickShortageStatus;
import com.flowzati.archone.inventory.movement.domain.valueobject.PickShortage;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 揀貨時缺的數量。寫入前呼叫端必須先鎖住所屬的庫存作業。 */
public interface PickShortageStore {
    boolean exists(UUID pickTaskId);

    void create(PickShortage shortage);

    void updateStatus(UUID pickTaskId, PickShortageStatus status);

    List<PickShortage> findWaitingByStockOperationId(UUID stockOperationId);

    /** 同貨主、同倉庫、同商品裡，等補貨等最久的那一筆。 */
    Optional<PickShortage> findLongestWaiting(UUID ownerId, UUID facilityId, String skuCode);

    /** 同貨主、同倉庫、同商品還在等補貨的總數。 */
    int sumWaitingQuantity(UUID ownerId, UUID facilityId, String skuCode);
}

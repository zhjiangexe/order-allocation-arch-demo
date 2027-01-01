package com.flowzati.archone.inventory.movement.application.store;

import com.flowzati.archone.inventory.movement.domain.valueobject.PutbackHold;
import java.util.List;
import java.util.UUID;

public interface PutbackHoldStore {

    void saveAll(List<PutbackHold> holds);

    /** 鎖住這一筆揀貨占住的庫存，入庫日早的在前面；同一筆揀貨一次只處理一個放回。 */
    List<PutbackHold> lockByPickTaskId(UUID pickTaskId);

    /** 存下已放回與沒放回的數量。 */
    void updateProgress(PutbackHold hold);
}

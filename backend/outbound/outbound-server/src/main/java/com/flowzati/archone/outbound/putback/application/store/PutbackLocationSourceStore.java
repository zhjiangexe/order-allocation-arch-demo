package com.flowzati.archone.outbound.putback.application.store;

import java.util.UUID;

public interface PutbackLocationSourceStore {

    /** 這個儲位是不是這座倉庫放貨的地方。 */
    boolean existsInFacility(UUID facilityId, UUID locationId);
}

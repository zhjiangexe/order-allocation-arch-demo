package com.flowzati.archone.outbound.process.application.store;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.outbound.process.application.result.PutbackWorkView;
import java.util.List;
import java.util.UUID;

public interface PutbackWorkViewStore {

    /** 這座倉庫還沒放完的取消單，先取消的在前面。 */
    List<PutbackWorkView> findUnfinished(UUID facilityId, AccessibleOwners owners, int limit);

    PutbackWorkView get(UUID putbackWorkId);
}

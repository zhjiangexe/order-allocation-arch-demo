package com.flowzati.archone.outbound.loading.application.store;

import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorRecord;
import java.util.List;
import java.util.UUID;

public interface DockDoorRecordStore {

    /** 與新增或修改在同一個交易內呼叫。 */
    void save(DockDoorRecord dockDoorRecord);

    /** 由新到舊。 */
    List<DockDoorRecord> findByDockDoor(UUID dockDoorId);
}

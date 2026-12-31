package com.flowzati.archone.outbound.picking.application.store;

import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PickingWorkStore {

    Optional<PickingWork> findById(UUID pickingWorkId);

    Optional<PickingWork> findByShipmentId(UUID shipmentId);

    Optional<PickingWork> findByPickTaskId(UUID pickTaskId);

    /** 儲位已決定、還沒開始揀的工作所屬的出貨單，依工作 ID 排序。 */
    List<UUID> findShipmentIdsWithOpenWork(int limit);

    void save(PickingWork pickingWork);

    /** 收回出貨單時刪除還沒開始的揀貨工作；同時有人開始揀的話，只有一邊成功。 */
    void delete(PickingWork pickingWork);
}

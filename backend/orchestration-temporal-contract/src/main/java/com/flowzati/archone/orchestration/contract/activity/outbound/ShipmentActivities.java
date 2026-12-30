package com.flowzati.archone.orchestration.contract.activity.outbound;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

/** Outbound Shipment capability 執行的 fulfillment Activity contract；不在 Activity 裡等待 Kafka reply。 */
@ActivityInterface
public interface ShipmentActivities {

    /** 執行中的流程靠這個名稱找到 worker，因此保留模組改名前的名稱。 */
    String TASK_QUEUE = "wms-activities";

    /**
     * 向 Outbound 下達庫存已保留的出庫需求，冪等建立 Shipment；已在等待補貨的 Shipment 會回到可排波次。
     * transaction 提交後回傳 receipt，不代表 Wave Release、備貨或 carrier handover 已完成。
     * implementation 必須保證 receipt 非 null；技術失敗直接拋出交給 Temporal retry。
     */
    // 保留既有 Activity type；模組與 Java 方法改名，不改變 Temporal history 中的識別。
    @ActivityMethod(name = "CreateWmsShipment")
    ReleaseToWarehouseActivityResult releaseToWarehouse(ReleaseToWarehouseActivityInput input);

    /** 儲位決定後冪等建立揀貨工作。 */
    @ActivityMethod(name = "CreatePickingWork")
    void createPickingWork(CreatePickingWorkActivityInput input);

    /** 指定儲位時貨不夠：停止派工，等重新保留後再由 {@link #releaseToWarehouse} 恢復。 */
    @ActivityMethod(name = "HoldShipmentForStock")
    void holdShipmentForStock(HoldShipmentForStockActivityInput input);

    /**
     * 冪等提交 Outbound cancellation command；相同 request ID、請求時間與原因可安全重播，不同 immutable
     * request 必須拒絕。Activity 回傳受理或拒絕結果，不等待實體 recovery。
     * 舊版 void Activity history 沒有回傳值，重播時仍依既有行為等待 Shipment terminal Signal。
     */
    @ActivityMethod(name = "CancelWmsShipment")
    CancelShipmentActivityStatus requestShipmentCancellation(CancelShipmentActivityInput input);
}

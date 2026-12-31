package com.flowzati.archone.orchestration.contract.activity.inventory;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

/** Inventory Allocation capability 執行的 fulfillment Activity contract。 */
@ActivityInterface
public interface InventoryAllocationActivities {

    // 目前 Inventory 與 Ordering 部署在同一 process，先保留既有 task queue 與 Workflow history。
    String TASK_QUEUE = "order-promising-activities";

    /**
     * 要求保留整張訂單的數量，可冪等重送。返回只代表 command 已執行；保留成功由 {@code stockReserved}
     * Signal 回報。implementation 以 Order 的
     * {@code ORDER/orderId/PRIMARY} source unit 為冪等鍵；已保留的 operation 不得再次保留。
     */
    @ActivityMethod(name = "RequestOrderAllocation")
    void requestAllocation(RequestAllocationActivityInput input);

    /** 出貨單放行後決定從哪些儲位拿貨。可冪等重送：已決定過就回傳同一份結果。 */
    @ActivityMethod(name = "AssignStockLocations")
    AssignStockLocationsActivityResult assignStockLocations(AssignStockLocationsActivityInput input);

    /** 出貨單收回後拿掉已指定的儲位，數量仍然保留。可冪等重送：沒有指定儲位時不做任何事。 */
    @ActivityMethod(name = "UnassignStockLocations")
    void unassignStockLocations(UnassignStockLocationsActivityInput input);
}

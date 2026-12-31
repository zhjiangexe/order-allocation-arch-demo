package com.flowzati.archone.outbound.shipment.application.store;

import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Shipment capability 的 persistence port。 */
public interface ShipmentStore {

    Optional<Shipment> findById(UUID shipmentId);

    Optional<Shipment> findByStockOperationId(UUID stockOperationId);

    /**
     * 讀出並更新版本號，即使呼叫端沒有修改出貨單。依出貨單狀態建立其他資料時使用：同時發生的取消會有一方失敗重試，
     * 不會在已取消的出貨單上留下工作。
     */
    Optional<Shipment> claimByStockOperationId(UUID stockOperationId);

    /** Outbound 自己持有 order-to-shipment correlation，取消流程不反查 order-promising。 */
    List<Shipment> findByOrderId(UUID orderId);

    /**
     * 找出已等待到期、仍未開始倉內作業的 Shipment ID。
     *
     * <p>Implementation 必須依 createdAt、Shipment ID 穩定排序後再套用 limit。只回傳 ID，避免
     * scheduler 掃描時提早載入 Shipment lines；真正處理時會在新的 transaction 重新讀取
     * aggregate 並再次檢查狀態。
     */
    List<UUID> findCreatedAtOrBefore(Instant cutoff, int limit);

    /** 取得等待 Outbound 完成停止作業與 recovery 的 Shipment IDs，依 request time、ID 穩定排序。 */
    List<UUID> findCancelling(int limit);

    void save(Shipment shipment);
}

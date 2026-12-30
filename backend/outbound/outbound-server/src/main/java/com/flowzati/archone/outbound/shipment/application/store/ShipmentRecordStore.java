package com.flowzati.archone.outbound.shipment.application.store;

import com.flowzati.archone.outbound.shipment.application.result.ShipmentRecordView;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import java.util.List;
import java.util.UUID;

/** 出貨單的操作紀錄；只能新增。 */
public interface ShipmentRecordStore {

    /** 必須與出貨單狀態的改變在同一個交易內。 */
    void save(ShipmentRecord shipmentRecord);

    /** 依發生順序。 */
    List<ShipmentRecordView> findByOrderId(UUID orderId);
}

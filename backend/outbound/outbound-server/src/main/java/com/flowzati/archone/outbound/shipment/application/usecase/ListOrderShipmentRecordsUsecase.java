package com.flowzati.archone.outbound.shipment.application.usecase;

import com.flowzati.archone.outbound.shipment.application.result.ShipmentRecordView;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 一張訂單的出貨單操作紀錄，依發生順序。 */
@Service
public class ListOrderShipmentRecordsUsecase {

    private final ShipmentRecordStore shipmentRecordStore;

    public ListOrderShipmentRecordsUsecase(ShipmentRecordStore shipmentRecordStore) {
        this.shipmentRecordStore = shipmentRecordStore;
    }

    @Transactional(readOnly = true)
    public List<ShipmentRecordView> list(UUID orderId) {
        return shipmentRecordStore.findByOrderId(orderId);
    }
}

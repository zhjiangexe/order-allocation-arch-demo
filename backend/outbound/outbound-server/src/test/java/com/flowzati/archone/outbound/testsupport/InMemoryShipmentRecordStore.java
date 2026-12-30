package com.flowzati.archone.outbound.testsupport;

import com.flowzati.archone.outbound.shipment.application.result.ShipmentRecordView;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 記下寫入的紀錄，讓流程測試能檢查每一步留下了什麼。 */
public class InMemoryShipmentRecordStore implements ShipmentRecordStore {

    private final List<ShipmentRecord> records = new ArrayList<>();

    @Override
    public void save(ShipmentRecord shipmentRecord) {
        records.add(shipmentRecord);
    }

    @Override
    public List<ShipmentRecordView> findByOrderId(UUID orderId) {
        throw new UnsupportedOperationException("Flow tests read the saved records directly");
    }

    public List<ShipmentRecordType> typesOf(UUID shipmentId) {
        return records.stream()
                .filter(saved -> saved.shipmentId().equals(shipmentId))
                .map(ShipmentRecord::type)
                .toList();
    }

    public List<ShipmentRecord> all() {
        return List.copyOf(records);
    }
}

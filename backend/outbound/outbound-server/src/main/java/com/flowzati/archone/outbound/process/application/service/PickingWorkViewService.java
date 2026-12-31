package com.flowzati.archone.outbound.process.application.service;

import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.process.application.result.PickingWorkView;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** 組出揀貨畫面要看的一張工作；開始、確認與重新整理回傳同樣的內容。 */
@Service
public class PickingWorkViewService {

    private final PickingWorkStore pickingWorkStore;
    private final ShipmentStore shipmentStore;

    public PickingWorkViewService(PickingWorkStore pickingWorkStore, ShipmentStore shipmentStore) {
        this.pickingWorkStore = pickingWorkStore;
        this.shipmentStore = shipmentStore;
    }

    public PickingWorkView view(UUID pickingWorkId) {
        PickingWork work = pickingWorkStore
                .findById(pickingWorkId)
                .orElseThrow(() -> new IllegalStateException("PickingWork not found: " + pickingWorkId));
        Shipment shipment = shipmentStore
                .findById(work.shipmentId())
                .orElseThrow(() -> new IllegalStateException("Shipment not found: " + work.shipmentId()));
        return PickingWorkView.from(shipment, work);
    }
}

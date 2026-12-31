package com.flowzati.archone.outbound.shipment.application.usecase;

import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentView;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentLoadViewStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 依 Order correlation 讀取 Outbound Shipment；不回查 Ordering。 */
@Service
public class GetOrderShipmentsUsecase {

    private final ShipmentStore shipmentStore;
    private final PickingWorkStore pickingWorkStore;
    private final CartonStore cartonStore;
    private final ShipmentLoadViewStore shipmentLoadViewStore;

    public GetOrderShipmentsUsecase(
            ShipmentStore shipmentStore,
            PickingWorkStore pickingWorkStore,
            CartonStore cartonStore,
            ShipmentLoadViewStore shipmentLoadViewStore) {
        this.shipmentStore = shipmentStore;
        this.pickingWorkStore = pickingWorkStore;
        this.cartonStore = cartonStore;
        this.shipmentLoadViewStore = shipmentLoadViewStore;
    }

    @Transactional(readOnly = true)
    public List<ShipmentView> query(UUID orderId) {
        if (orderId == null) {
            throw new IllegalArgumentException("Order ID is required");
        }
        return shipmentStore.findByOrderId(orderId).stream()
                .map(shipment -> ShipmentView.from(
                        shipment,
                        pickingWorkStore.findByShipmentId(shipment.id()).orElse(null),
                        cartonStore.findByShipmentId(shipment.id()),
                        shipment.isStoppedByCancellation()
                                ? null
                                : shipmentLoadViewStore
                                        .findByShipmentId(shipment.id())
                                        .orElse(null)))
                .toList();
    }
}

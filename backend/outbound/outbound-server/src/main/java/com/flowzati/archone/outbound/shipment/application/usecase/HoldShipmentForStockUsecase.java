package com.flowzati.archone.outbound.shipment.application.usecase;

import com.flowzati.archone.outbound.shipment.application.invocation.HoldShipmentForStockCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 放行後才發現貨不夠：出貨單離開波次等待，重新保留後由 {@link CreateShipmentUsecase} 讓它回到可排波次。 */
@Service
public class HoldShipmentForStockUsecase {

    private final ShipmentStore shipmentStore;

    public HoldShipmentForStockUsecase(ShipmentStore shipmentStore) {
        this.shipmentStore = shipmentStore;
    }

    @Transactional
    public void execute(HoldShipmentForStockCommand command) {
        shipmentStore.findByStockOperationId(command.stockOperationId()).ifPresent(shipment -> {
            if (shipment.holdForStock()) {
                shipmentStore.save(shipment);
            }
        });
    }
}

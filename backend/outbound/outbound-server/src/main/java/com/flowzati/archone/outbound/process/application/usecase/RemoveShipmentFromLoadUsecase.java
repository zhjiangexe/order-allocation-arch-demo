package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadRecordStore;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadErrorCode;
import com.flowzati.archone.outbound.packing.application.store.CartonRecordStore;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.application.store.PackingWorkStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.process.application.enums.LoadShipmentErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.RemoveShipmentFromLoadCommand;
import com.flowzati.archone.outbound.process.application.service.PackingService;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 把出貨單整張移出班車，要寫原因；之後可以排到別班車。
 *
 * <p>已經上車的箱子一起搬下來，放回上車前的門口。交接之前都可以移出，停止加箱之後也可以。
 */
@Service
public class RemoveShipmentFromLoadUsecase {

    private final PackingService packingService;
    private final PackingWorkStore packingWorkStore;
    private final CartonStore cartonStore;
    private final CartonRecordStore cartonRecordStore;
    private final OutboundLoadStore outboundLoadStore;
    private final OutboundLoadRecordStore outboundLoadRecordStore;

    public RemoveShipmentFromLoadUsecase(
            PackingService packingService,
            PackingWorkStore packingWorkStore,
            CartonStore cartonStore,
            CartonRecordStore cartonRecordStore,
            OutboundLoadStore outboundLoadStore,
            OutboundLoadRecordStore outboundLoadRecordStore) {
        this.packingService = packingService;
        this.packingWorkStore = packingWorkStore;
        this.cartonStore = cartonStore;
        this.cartonRecordStore = cartonRecordStore;
        this.outboundLoadStore = outboundLoadStore;
        this.outboundLoadRecordStore = outboundLoadRecordStore;
    }

    @Transactional
    public void handle(RemoveShipmentFromLoadCommand command) {
        // 與掃箱子的順序相同：先鎖包裝工作，再鎖班車。
        packingWorkStore.lockByShipmentId(command.shipmentId());
        OutboundLoad load = outboundLoadStore
                .findByIdForUpdate(command.facilityId(), command.loadId())
                .orElseThrow(() -> new NotFoundException(
                        OutboundLoadErrorCode.NOT_FOUND, "Outbound load not found: " + command.loadId()));
        Shipment shipment = packingService.requireShipment(command.shipmentId(), command.owners());
        if (!load.removeShipment(shipment.id())) {
            throw new ApplicationConflictException(
                    LoadShipmentErrorCode.SHIPMENT_NOT_ON_LOAD, "Shipment is not on this load: " + shipment.id());
        }
        List<Carton> unloaded = cartonStore.findByShipmentId(shipment.id()).stream()
                .filter(Carton::isLoaded)
                .toList();
        unloaded.forEach(Carton::unload);
        cartonStore.saveAll(unloaded);
        cartonRecordStore.saveAll(unloaded.stream()
                .map(carton -> carton.unloadedRecord(load.id(), command.userId(), command.reason()))
                .toList());
        outboundLoadStore.save(load);
        outboundLoadRecordStore.save(
                load.shipmentRemovedRecord(shipment.id(), command.reason(), command.removedAt(), command.userId()));
    }
}

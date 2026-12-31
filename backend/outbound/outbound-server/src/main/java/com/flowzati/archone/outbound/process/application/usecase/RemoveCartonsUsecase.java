package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.packing.application.store.CartonRecordStore;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.packing.domain.aggregate.PackingWork;
import com.flowzati.archone.outbound.process.application.enums.PackingProcessErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.RemoveCartonsCommand;
import com.flowzati.archone.outbound.process.application.result.PackingView;
import com.flowzati.archone.outbound.process.application.service.PackingService;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 包裝時拿掉箱子，要寫原因；箱子的資料留著，只是不再算進裝箱數量，物流單號也可以再用。
 *
 * <p>已經移除的箱子重送時跳過，不會多一筆紀錄。
 */
@Service
public class RemoveCartonsUsecase {

    private final PackingService packingService;
    private final CartonStore cartonStore;
    private final CartonRecordStore cartonRecordStore;

    public RemoveCartonsUsecase(
            PackingService packingService, CartonStore cartonStore, CartonRecordStore cartonRecordStore) {
        this.packingService = packingService;
        this.cartonStore = cartonStore;
        this.cartonRecordStore = cartonRecordStore;
    }

    @Transactional
    public PackingView handle(RemoveCartonsCommand command) {
        Shipment shipment = packingService.requireShipment(command.shipmentId(), command.owners());
        packingService.requireNotStoppedByCancellation(shipment);
        PackingWork work = packingService.lockStartedWork(shipment);
        work.requireInProgress();
        Map<UUID, Carton> cartons = cartonStore.findByShipmentId(shipment.id()).stream()
                .collect(Collectors.toMap(Carton::id, Function.identity()));
        List<Carton> removed = new ArrayList<>();
        for (UUID cartonId : command.cartonIds()) {
            Carton carton = cartons.get(cartonId);
            if (carton == null) {
                throw new NotFoundException(PackingProcessErrorCode.CARTON_NOT_FOUND, "Carton not found: " + cartonId);
            }
            if (carton.remove()) {
                removed.add(carton);
            }
        }
        cartonStore.saveAll(removed);
        cartonRecordStore.saveAll(removed.stream()
                .map(carton -> carton.removedRecord(command.userId(), command.reason()))
                .toList());
        return packingService.view(shipment);
    }
}

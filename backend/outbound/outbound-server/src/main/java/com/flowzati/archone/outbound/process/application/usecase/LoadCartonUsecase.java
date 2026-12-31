package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import com.flowzati.archone.outbound.packing.application.store.CartonRecordStore;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.application.store.PackingWorkStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.packing.domain.enums.CartonStatus;
import com.flowzati.archone.outbound.process.application.enums.LoadingErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.LoadCartonCommand;
import com.flowzati.archone.outbound.process.application.result.LoadCartonResult;
import com.flowzati.archone.outbound.process.application.result.LoadingProblem;
import com.flowzati.archone.outbound.process.application.service.LoadingService;
import com.flowzati.archone.outbound.process.application.service.PackingService;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 掃一箱上車。這張單要先通過所有檢查才能搬；有問題時不上車，並一次列出全部原因。
 *
 * <p>已經在車上的箱子再掃一次，結果相同，也不多留紀錄。
 */
@Service
public class LoadCartonUsecase {

    private final PackingService packingService;
    private final LoadingService loadingService;
    private final PackingWorkStore packingWorkStore;
    private final OutboundLoadStore outboundLoadStore;
    private final CartonStore cartonStore;
    private final CartonRecordStore cartonRecordStore;

    public LoadCartonUsecase(
            PackingService packingService,
            LoadingService loadingService,
            PackingWorkStore packingWorkStore,
            OutboundLoadStore outboundLoadStore,
            CartonStore cartonStore,
            CartonRecordStore cartonRecordStore) {
        this.packingService = packingService;
        this.loadingService = loadingService;
        this.packingWorkStore = packingWorkStore;
        this.outboundLoadStore = outboundLoadStore;
        this.cartonStore = cartonStore;
        this.cartonRecordStore = cartonRecordStore;
    }

    @Transactional
    public LoadCartonResult handle(LoadCartonCommand command) {
        UUID shipmentId = cartonStore
                .findShipmentIdByCartonNo(command.cartonNo())
                .orElseThrow(() -> cartonNotFound(command.cartonNo()));
        // 順序與集貨相同：先鎖這張單的包裝工作，再鎖班車。不同的單可以同時上同一班車。
        packingWorkStore.lockByShipmentId(shipmentId);
        Shipment shipment = packingService.requireShipment(shipmentId, command.owners());
        if (!shipment.facilityId().equals(command.facilityId())) {
            throw cartonNotFound(command.cartonNo());
        }
        List<Carton> cartons = cartonStore.findByShipmentId(shipmentId).stream()
                .filter(carton -> carton.status() != CartonStatus.REMOVED)
                .toList();
        Carton carton = cartons.stream()
                .filter(candidate -> candidate.cartonNo().equals(command.cartonNo()))
                .findFirst()
                .orElseThrow(() -> new ApplicationConflictException(
                        LoadingErrorCode.CARTON_REMOVED, "Carton was removed: " + command.cartonNo()));
        OutboundLoad load = outboundLoadStore
                .findByShipmentIdForShare(shipmentId)
                .filter(candidate -> candidate.id().equals(command.loadId()))
                .orElseThrow(() -> new ApplicationConflictException(
                        LoadingErrorCode.CARTON_NOT_ON_LOAD,
                        "Shipment of the carton is not on this load: " + command.cartonNo()));
        load.requireOpen();
        List<LoadingProblem> problems = loadingService.problemsBeforeLoading(shipment, load, cartons);
        if (problems.isEmpty() && carton.loadOnto(load.id())) {
            cartonStore.saveAll(List.of(carton));
            cartonRecordStore.saveAll(List.of(carton.loadedRecord(command.userId())));
        }
        return new LoadCartonResult(
                carton.cartonNo(),
                carton.isLoaded(),
                shipment.id(),
                shipment.externalOrderNo(),
                cartons.indexOf(carton) + 1,
                cartons.size(),
                (int) cartons.stream().filter(Carton::isLoaded).count(),
                problems);
    }

    private static NotFoundException cartonNotFound(String cartonNo) {
        return new NotFoundException(LoadingErrorCode.CARTON_NOT_FOUND, "Carton not found: " + cartonNo);
    }
}

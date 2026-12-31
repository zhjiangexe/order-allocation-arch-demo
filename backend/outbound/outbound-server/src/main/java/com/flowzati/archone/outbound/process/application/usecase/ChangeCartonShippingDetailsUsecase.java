package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.packing.application.enums.PackingApplicationErrorCode;
import com.flowzati.archone.outbound.packing.application.store.CartonRecordStore;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.packing.domain.aggregate.PackingWork;
import com.flowzati.archone.outbound.process.application.enums.PackingProcessErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.ChangeCartonShippingDetailsCommand;
import com.flowzati.archone.outbound.process.application.result.PackingView;
import com.flowzati.archone.outbound.process.application.service.PackingService;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 包裝時改一個箱子的物流單號與重量，留下改前與改後；送來的值與現在相同時不留紀錄。 */
@Service
public class ChangeCartonShippingDetailsUsecase {

    private final PackingService packingService;
    private final CartonStore cartonStore;
    private final CartonRecordStore cartonRecordStore;

    public ChangeCartonShippingDetailsUsecase(
            PackingService packingService, CartonStore cartonStore, CartonRecordStore cartonRecordStore) {
        this.packingService = packingService;
        this.cartonStore = cartonStore;
        this.cartonRecordStore = cartonRecordStore;
    }

    @Transactional
    public PackingView handle(ChangeCartonShippingDetailsCommand command) {
        Shipment shipment = packingService.requireShipment(command.shipmentId(), command.owners());
        packingService.requireNotStoppedByCancellation(shipment);
        PackingWork work = packingService.lockStartedWork(shipment);
        work.requireInProgress();
        List<Carton> cartons = cartonStore.findByShipmentId(shipment.id());
        Carton carton = cartons.stream()
                .filter(candidate -> candidate.id().equals(command.cartonId()))
                .findFirst()
                .orElseThrow(() -> new NotFoundException(
                        PackingProcessErrorCode.CARTON_NOT_FOUND, "Carton not found: " + command.cartonId()));
        String trackingNoBefore = carton.trackingNo();
        Integer weightGramsBefore = carton.weightGrams();
        if (!carton.changeShippingDetails(command.trackingNo(), command.weightGrams())) {
            return packingService.view(shipment);
        }
        String trackingNo = carton.trackingNo();
        if (trackingNo != null && !trackingNo.equals(trackingNoBefore)) {
            work.requireTrackingNoUsable(
                    trackingNo,
                    1,
                    cartons.stream().filter(other -> other != carton).toList(),
                    packingService.requirementsOf(shipment));
            if (!cartonStore.claimTrackingNo(shipment.carrierId(), trackingNo, shipment.id())) {
                throw new ApplicationConflictException(
                        PackingApplicationErrorCode.TRACKING_NO_USED_BY_ANOTHER_SHIPMENT,
                        "Tracking number is already used by another shipment: " + trackingNo);
            }
        }
        cartonStore.saveAll(List.of(carton));
        cartonRecordStore.saveAll(
                List.of(carton.shippingDetailsChangedRecord(trackingNoBefore, weightGramsBefore, command.userId())));
        return packingService.view(shipment);
    }
}

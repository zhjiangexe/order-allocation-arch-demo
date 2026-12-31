package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.packing.application.enums.PackingApplicationErrorCode;
import com.flowzati.archone.outbound.packing.application.store.CartonRecordStore;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.packing.domain.aggregate.PackingWork;
import com.flowzati.archone.outbound.packing.domain.valueobject.CartonLine;
import com.flowzati.archone.outbound.process.application.invocation.PackCartonsCommand;
import com.flowzati.archone.outbound.process.application.result.PackingView;
import com.flowzati.archone.outbound.process.application.service.PackingService;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 建立一個或多個內容相同的箱子；人員與模擬作業共用。
 *
 * <p>每個商品加上已經裝的不能超過揀到的數量。同一個建箱編號重送時，直接回傳目前的內容，不會再建一次。
 */
@Service
public class PackCartonsUsecase {

    private final PackingService packingService;
    private final CartonStore cartonStore;
    private final CartonRecordStore cartonRecordStore;

    public PackCartonsUsecase(
            PackingService packingService, CartonStore cartonStore, CartonRecordStore cartonRecordStore) {
        this.packingService = packingService;
        this.cartonStore = cartonStore;
        this.cartonRecordStore = cartonRecordStore;
    }

    @Transactional
    public PackingView handle(PackCartonsCommand command) {
        Shipment shipment = packingService.requireShipment(command.shipmentId(), command.owners());
        PackingWork work = packingService.lockStartedWork(shipment);
        if (cartonStore.existsByPackRequest(shipment.id(), command.requestId())) {
            return packingService.view(shipment);
        }
        packingService.requireNotStoppedByCancellation(shipment);
        List<Carton> cartons = cartonStore.findByShipmentId(shipment.id());
        List<CartonLine> lines = command.lines().stream()
                .map(line -> new CartonLine(line.skuCode(), line.quantity()))
                .toList();
        work.requireRoomFor(lines, command.cartonCount(), cartons);
        String trackingNo = command.trackingNo() == null || command.trackingNo().isBlank()
                ? null
                : command.trackingNo().strip();
        if (trackingNo != null && shipment.carrierId() != null) {
            work.requireTrackingNoUsable(
                    trackingNo, command.cartonCount(), cartons, packingService.requirementsOf(shipment));
            if (!cartonStore.claimTrackingNo(shipment.carrierId(), trackingNo, shipment.id())) {
                throw new ApplicationConflictException(
                        PackingApplicationErrorCode.TRACKING_NO_USED_BY_ANOTHER_SHIPMENT,
                        "Tracking number is already used by another shipment: " + trackingNo);
            }
        }
        List<Carton> packed = cartonStore.nextCartonNos(command.cartonCount()).stream()
                .map(cartonNo -> Carton.pack(
                        IdGenerator.nextId(),
                        shipment.id(),
                        cartonNo,
                        shipment.carrierId(),
                        lines,
                        trackingNo,
                        command.weightGrams(),
                        command.requestId(),
                        command.userId(),
                        command.packedAt()))
                .toList();
        cartonStore.saveAll(packed);
        cartonRecordStore.saveAll(packed.stream().map(Carton::packedRecord).toList());
        return packingService.view(shipment);
    }
}

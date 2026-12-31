package com.flowzati.archone.outbound.process.application.service;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.process.application.enums.CartonStagingErrorCode;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** 集貨掃描共用的步驟：用箱號找出貨單，以及判斷這個箱子現在能不能放到門口。 */
@Service
public class CartonStagingService {

    private final PackingService packingService;
    private final CartonStore cartonStore;

    public CartonStagingService(PackingService packingService, CartonStore cartonStore) {
        this.packingService = packingService;
        this.cartonStore = cartonStore;
    }

    public UUID requireShipmentId(String cartonNo) {
        return cartonStore.findShipmentIdByCartonNo(cartonNo).orElseThrow(() -> cartonNotFound(cartonNo));
    }

    /** 別座倉庫的箱子視為不存在。 */
    public StageableCarton requireStageable(
            UUID shipmentId, String cartonNo, UUID facilityId, AccessibleOwners owners) {
        Shipment shipment = packingService.requireShipment(shipmentId, owners);
        if (!shipment.facilityId().equals(facilityId)) {
            throw cartonNotFound(cartonNo);
        }
        if (shipment.isStoppedByCancellation()) {
            throw rejected(CartonStagingErrorCode.STOPPED_BY_CANCELLATION, "Shipment is cancelled", cartonNo);
        }
        List<Carton> cartons = cartonStore.findByShipmentId(shipmentId);
        Carton carton = cartons.stream()
                .filter(candidate -> candidate.cartonNo().equals(cartonNo))
                .findFirst()
                .orElseThrow(() -> cartonNotFound(cartonNo));
        if (!carton.isPacked()) {
            throw rejected(CartonStagingErrorCode.CARTON_REMOVED, "Carton was removed", cartonNo);
        }
        if (shipment.status() == ShipmentStatus.HANDED_OVER_TO_CARRIER) {
            throw rejected(CartonStagingErrorCode.CLOSED, "Shipment was handed over", cartonNo);
        }
        if (shipment.status() != ShipmentStatus.PACKED && shipment.status() != ShipmentStatus.STAGED) {
            throw rejected(CartonStagingErrorCode.PACKING_NOT_COMPLETED, "Packing is not completed", cartonNo);
        }
        if (carton.isLoaded()) {
            throw rejected(CartonStagingErrorCode.ALREADY_LOADED, "Carton is already on the load", cartonNo);
        }
        return new StageableCarton(
                shipment, cartons.stream().filter(Carton::isPacked).toList(), carton);
    }

    public ApplicationConflictException notOnLoad(String cartonNo) {
        return rejected(CartonStagingErrorCode.SHIPMENT_NOT_ON_LOAD, "Shipment is not on any load", cartonNo);
    }

    private static NotFoundException cartonNotFound(String cartonNo) {
        return new NotFoundException(CartonStagingErrorCode.CARTON_NOT_FOUND, "Carton not found: " + cartonNo);
    }

    private static ApplicationConflictException rejected(CartonStagingErrorCode code, String message, String cartonNo) {
        return new ApplicationConflictException(code, message + ": " + cartonNo);
    }

    /** @param packedCartons 這張單還在的箱子，依箱號排序，{@code carton} 也在裡面 */
    public record StageableCarton(Shipment shipment, List<Carton> packedCartons, Carton carton) {}
}

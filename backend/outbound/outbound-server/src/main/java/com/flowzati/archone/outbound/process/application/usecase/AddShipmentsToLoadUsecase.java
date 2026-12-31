package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.loading.application.enums.OutboundLoadErrorCode;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadRecordStore;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import com.flowzati.archone.outbound.process.application.enums.LoadShipmentErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.AddShipmentsToLoadCommand;
import com.flowzati.archone.outbound.process.application.result.AddShipmentsToLoadResult;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 把出貨單排進一班車；還沒包好的也可以先排。怎麼送與物流商必須和這班車相同。
 *
 * <p>送出前已經排到別班車、取消或交運的單略過，其餘照常加入。
 */
@Service
public class AddShipmentsToLoadUsecase {

    private final OutboundLoadStore outboundLoadStore;
    private final OutboundLoadRecordStore outboundLoadRecordStore;
    private final ShipmentStore shipmentStore;

    public AddShipmentsToLoadUsecase(
            OutboundLoadStore outboundLoadStore,
            OutboundLoadRecordStore outboundLoadRecordStore,
            ShipmentStore shipmentStore) {
        this.outboundLoadStore = outboundLoadStore;
        this.outboundLoadRecordStore = outboundLoadRecordStore;
        this.shipmentStore = shipmentStore;
    }

    @Transactional
    public AddShipmentsToLoadResult handle(AddShipmentsToLoadCommand command) {
        OutboundLoad load = outboundLoadStore
                .findByIdForUpdate(command.facilityId(), command.loadId())
                .orElseThrow(() -> new NotFoundException(
                        OutboundLoadErrorCode.NOT_FOUND, "Outbound load not found: " + command.loadId()));
        List<UUID> added = new ArrayList<>();
        List<UUID> onLoad = new ArrayList<>();
        List<UUID> skipped = new ArrayList<>();
        for (UUID shipmentId : command.shipmentIds()) {
            Shipment shipment = shipmentStore
                    .findById(shipmentId)
                    .orElseThrow(() -> new IllegalArgumentException("Shipment not found: " + shipmentId));
            command.owners().requireAccess(shipment.ownerId());
            if (!shipment.facilityId().equals(load.facilityId())) {
                throw new IllegalArgumentException("Shipment belongs to another facility: " + shipmentId);
            }
            if (load.shipmentIds().contains(shipmentId)) {
                onLoad.add(shipmentId);
            } else if (!isAddable(shipment)) {
                skipped.add(shipmentId);
            } else if (!load.carries(shipment.deliveryMethod(), shipment.carrierId())) {
                throw new ApplicationConflictException(
                        LoadShipmentErrorCode.DELIVERY_MISMATCH,
                        "Shipment is not delivered by this load: " + shipment.externalOrderNo());
            } else {
                load.addShipment(shipmentId);
                added.add(shipmentId);
                onLoad.add(shipmentId);
            }
        }
        if (onLoad.isEmpty()) {
            throw new ApplicationConflictException(
                    LoadShipmentErrorCode.NO_ADDABLE_SHIPMENT,
                    "None of the selected shipments can be added to a load any more");
        }
        outboundLoadStore.save(load);
        added.forEach(shipmentId -> outboundLoadRecordStore.save(
                load.shipmentAddedRecord(shipmentId, command.addedAt(), command.userId())));
        return new AddShipmentsToLoadResult(onLoad, skipped);
    }

    private boolean isAddable(Shipment shipment) {
        return !shipment.isStoppedByCancellation()
                && shipment.status() != ShipmentStatus.HANDED_OVER_TO_CARRIER
                && outboundLoadStore.findByShipmentId(shipment.id()).isEmpty();
    }
}

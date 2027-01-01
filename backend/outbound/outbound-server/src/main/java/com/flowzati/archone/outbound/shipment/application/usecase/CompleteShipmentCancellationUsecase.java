package com.flowzati.archone.outbound.shipment.application.usecase;

import com.flowzati.archone.outbound.shipment.application.event.ShipmentCancellationCompleted;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentCancelled;
import com.flowzati.archone.outbound.shipment.application.invocation.CompleteShipmentCancellationCommand;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentCancellationCompletedPublisher;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentCancelledPublisher;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 完成一張 Shipment 的停止作業與必要 recovery，並發布唯一的取消終態。 */
@Service
public class CompleteShipmentCancellationUsecase {

    private final ShipmentStore shipmentStore;
    private final ShipmentRecordStore shipmentRecordStore;
    private final ShipmentCancelledPublisher shipmentCancelledPublisher;
    private final ShipmentCancellationCompletedPublisher shipmentCancellationCompletedPublisher;

    public CompleteShipmentCancellationUsecase(
            ShipmentStore shipmentStore,
            ShipmentRecordStore shipmentRecordStore,
            ShipmentCancelledPublisher shipmentCancelledPublisher,
            ShipmentCancellationCompletedPublisher shipmentCancellationCompletedPublisher) {
        this.shipmentStore = shipmentStore;
        this.shipmentRecordStore = shipmentRecordStore;
        this.shipmentCancelledPublisher = shipmentCancelledPublisher;
        this.shipmentCancellationCompletedPublisher = shipmentCancellationCompletedPublisher;
    }

    @Transactional
    public void execute(CompleteShipmentCancellationCommand command) {
        UUID shipmentId = command.shipmentId();
        Instant completedAt = command.completedAt();
        Shipment shipment = shipmentStore
                .findById(shipmentId)
                .orElseThrow(() -> new IllegalStateException("Shipment not found: " + shipmentId));
        if (!shipment.completeCancellation(completedAt)) {
            return;
        }
        shipmentStore.save(shipment);
        shipmentRecordStore.save(ShipmentRecord.forCancellation(
                shipment.id(), ShipmentRecordType.CANCELLED, shipment.cancellationRequestId()));
        shipmentCancellationCompletedPublisher.publish(new ShipmentCancellationCompleted(shipment.id(), completedAt));
        shipmentCancelledPublisher.publish(ShipmentCancelled.from(shipment, command.pickedGoods()));
    }
}

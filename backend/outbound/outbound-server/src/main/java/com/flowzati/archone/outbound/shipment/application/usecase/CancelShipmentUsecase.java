package com.flowzati.archone.outbound.shipment.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentCancellationCompleted;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentCancellationStarted;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentCancelled;
import com.flowzati.archone.outbound.shipment.application.invocation.CancelShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentCancellationCompletedPublisher;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentCancellationStartedPublisher;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentCancelledPublisher;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.CancelShipmentStatus;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentCancellationState;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CancelShipmentUsecase {

    private final ShipmentStore shipmentStore;
    private final ShipmentRecordStore shipmentRecordStore;
    private final ShipmentCancelledPublisher shipmentCancelledPublisher;
    private final ShipmentCancellationCompletedPublisher shipmentCancellationCompletedPublisher;
    private final ShipmentCancellationStartedPublisher shipmentCancellationStartedPublisher;
    private final BusinessClock appClock;

    public CancelShipmentUsecase(
            ShipmentStore shipmentStore,
            ShipmentRecordStore shipmentRecordStore,
            ShipmentCancelledPublisher shipmentCancelledPublisher,
            ShipmentCancellationCompletedPublisher shipmentCancellationCompletedPublisher,
            ShipmentCancellationStartedPublisher shipmentCancellationStartedPublisher,
            BusinessClock appClock) {
        this.shipmentStore = shipmentStore;
        this.shipmentRecordStore = shipmentRecordStore;
        this.shipmentCancelledPublisher = shipmentCancelledPublisher;
        this.shipmentCancellationCompletedPublisher = shipmentCancellationCompletedPublisher;
        this.shipmentCancellationStartedPublisher = shipmentCancellationStartedPublisher;
        this.appClock = appClock;
    }

    @Transactional
    public CancelShipmentStatus handle(CancelShipmentCommand command) {
        Shipment shipment = shipmentStore
                .findById(command.shipmentId())
                .orElseThrow(() -> new IllegalStateException("Shipment not found: " + command.shipmentId()));
        boolean firstRequest = shipment.cancellationStateValue().isEmpty();
        Instant handledAt = appClock.instant();
        CancelShipmentStatus status =
                shipment.cancel(command.requestId(), command.requestedAt(), command.reason(), handledAt);
        shipmentStore.save(shipment);
        if (firstRequest && status == CancelShipmentStatus.REJECTED) {
            shipmentRecordStore.save(ShipmentRecord.forCancellation(
                    shipment.id(), ShipmentRecordType.CANCELLATION_REJECTED, command.requestId()));
        }
        if (status == CancelShipmentStatus.ACCEPTED
                && shipment.cancellationStateValue().orElse(null) == ShipmentCancellationState.COMPLETED) {
            shipmentRecordStore.save(
                    ShipmentRecord.forCancellation(shipment.id(), ShipmentRecordType.CANCELLED, command.requestId()));
            shipmentCancellationCompletedPublisher.publish(
                    new ShipmentCancellationCompleted(shipment.id(), shipment.cancelledAt()));
            shipmentCancelledPublisher.publish(ShipmentCancelled.from(shipment, List.of()));
        }
        if (status == CancelShipmentStatus.ACCEPTED && shipment.status() == ShipmentStatus.CANCELLING) {
            shipmentCancellationStartedPublisher.publish(
                    new ShipmentCancellationStarted(shipment.id(), command.requestId(), handledAt));
        }
        return status;
    }
}

package com.flowzati.archone.outbound.testsupport;

import com.flowzati.archone.outbound.dispatch.application.event.ShipmentDispatchStatusChanged;
import com.flowzati.archone.outbound.dispatch.application.port.ShipmentDispatchStatusChangedPublisher;
import com.flowzati.archone.outbound.dispatch.application.port.ShipmentHandedOverPublisher;
import com.flowzati.archone.outbound.dispatch.application.store.ShipmentDispatchStore;
import com.flowzati.archone.outbound.picking.application.event.PickingWorkStatusChanged;
import com.flowzati.archone.outbound.picking.application.port.PickingWorkStatusChangedPublisher;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.process.application.usecase.CloseCancelledShipmentWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.RecordDispatchProgressUsecase;
import com.flowzati.archone.outbound.process.application.usecase.RecordPickingProgressUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ReleaseShipmentsUsecase;
import com.flowzati.archone.outbound.process.entrypoint.event.WarehouseProcessEventListener;
import com.flowzati.archone.outbound.settings.application.store.OutboundSettingsStore;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentCancellationCompleted;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentCancellationCompletedPublisher;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentReleasedPublisher;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.wave.application.event.WaveReleased;
import com.flowzati.archone.outbound.wave.application.port.WaveReleasedPublisher;

public class SynchronousOutboundDomainEvents
        implements WaveReleasedPublisher,
                PickingWorkStatusChangedPublisher,
                ShipmentCancellationCompletedPublisher,
                ShipmentDispatchStatusChangedPublisher {

    private final WarehouseProcessEventListener handlers;

    public SynchronousOutboundDomainEvents(
            ShipmentStore shipmentStore,
            OutboundSettingsStore outboundSettingsStore,
            ShipmentRecordStore shipmentRecordStore,
            PickingWorkStore pickingWorkStore,
            ShipmentDispatchStore shipmentDispatchStore,
            InMemoryPackingStores packingStores,
            ShipmentReleasedPublisher shipmentReleasedPublisher,
            ShipmentHandedOverPublisher shipmentHandedOverPublisher) {
        handlers = new WarehouseProcessEventListener(
                new ReleaseShipmentsUsecase(
                        shipmentStore, outboundSettingsStore, shipmentRecordStore, shipmentReleasedPublisher),
                new RecordPickingProgressUsecase(shipmentStore, shipmentRecordStore),
                new CloseCancelledShipmentWorkUsecase(
                        pickingWorkStore,
                        shipmentDispatchStore,
                        packingStores.works(),
                        packingStores.cartons(),
                        packingStores.records()),
                new RecordDispatchProgressUsecase(shipmentStore, shipmentRecordStore, shipmentHandedOverPublisher));
    }

    @Override
    public void publish(WaveReleased event) {
        handlers.on(event);
    }

    @Override
    public void publish(PickingWorkStatusChanged event) {
        handlers.on(event);
    }

    @Override
    public void publish(ShipmentCancellationCompleted event) {
        handlers.on(event);
    }

    @Override
    public void publish(ShipmentDispatchStatusChanged event) {
        handlers.on(event);
    }
}

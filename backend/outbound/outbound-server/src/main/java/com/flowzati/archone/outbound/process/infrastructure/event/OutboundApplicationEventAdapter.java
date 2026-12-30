package com.flowzati.archone.outbound.process.infrastructure.event;

import com.flowzati.archone.outbound.dispatch.application.event.ShipmentDispatchStatusChanged;
import com.flowzati.archone.outbound.dispatch.application.port.ShipmentDispatchStatusChangedPublisher;
import com.flowzati.archone.outbound.picking.application.event.PickingWorkStatusChanged;
import com.flowzati.archone.outbound.picking.application.port.PickingWorkStatusChangedPublisher;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentCancellationCompleted;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentCancellationCompletedPublisher;
import com.flowzati.archone.outbound.wave.application.event.WaveReleased;
import com.flowzati.archone.outbound.wave.application.port.WaveReleasedPublisher;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/** Outbound 內部的 Application Event 發布：同步交給 entrypoint.event 的 Listener，Listener 失敗會讓原交易一起 rollback。 */
@Component
public class OutboundApplicationEventAdapter
        implements WaveReleasedPublisher,
                PickingWorkStatusChangedPublisher,
                ShipmentCancellationCompletedPublisher,
                ShipmentDispatchStatusChangedPublisher {

    private final ApplicationEventPublisher events;

    public OutboundApplicationEventAdapter(ApplicationEventPublisher events) {
        this.events = events;
    }

    @Override
    public void publish(WaveReleased event) {
        events.publishEvent(event);
    }

    @Override
    public void publish(PickingWorkStatusChanged event) {
        events.publishEvent(event);
    }

    @Override
    public void publish(ShipmentCancellationCompleted event) {
        events.publishEvent(event);
    }

    @Override
    public void publish(ShipmentDispatchStatusChanged event) {
        events.publishEvent(event);
    }
}

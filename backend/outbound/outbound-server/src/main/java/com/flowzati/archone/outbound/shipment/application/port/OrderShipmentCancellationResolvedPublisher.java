package com.flowzati.archone.outbound.shipment.application.port;

import com.flowzati.archone.outbound.shipment.application.event.OrderShipmentCancellationResolved;

public interface OrderShipmentCancellationResolvedPublisher {
    void publish(OrderShipmentCancellationResolved event);
}

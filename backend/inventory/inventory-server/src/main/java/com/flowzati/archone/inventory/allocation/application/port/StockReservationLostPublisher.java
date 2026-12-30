package com.flowzati.archone.inventory.allocation.application.port;

import com.flowzati.archone.inventory.allocation.application.event.StockReservationLost;

public interface StockReservationLostPublisher {

    void publish(StockReservationLost event);
}

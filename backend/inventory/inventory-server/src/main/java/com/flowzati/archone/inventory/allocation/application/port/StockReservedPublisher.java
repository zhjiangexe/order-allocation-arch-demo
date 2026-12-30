package com.flowzati.archone.inventory.allocation.application.port;

import com.flowzati.archone.inventory.allocation.application.event.StockReserved;

public interface StockReservedPublisher {

    void publish(StockReserved event);
}

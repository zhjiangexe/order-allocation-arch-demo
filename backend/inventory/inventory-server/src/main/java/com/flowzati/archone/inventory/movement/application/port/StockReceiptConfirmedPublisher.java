package com.flowzati.archone.inventory.movement.application.port;

import com.flowzati.archone.inventory.movement.application.event.StockReceiptConfirmed;

/** 回報收貨已加入庫存，讓 Usecase 不依賴對外訊息格式。 */
@FunctionalInterface
public interface StockReceiptConfirmedPublisher {

    void publish(StockReceiptConfirmed event);
}

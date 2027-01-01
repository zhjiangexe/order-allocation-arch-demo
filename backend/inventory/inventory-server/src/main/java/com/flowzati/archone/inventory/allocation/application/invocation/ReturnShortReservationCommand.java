package com.flowzati.archone.inventory.allocation.application.invocation;

import com.flowzati.archone.inventory.allocation.application.state.ReservationQueueKey;
import java.util.Objects;

/** 檢查一個貨主在一座倉庫的一個商品，貨不夠給全部已保留的單時退回一張。 */
public record ReturnShortReservationCommand(ReservationQueueKey queueKey) {

    public ReturnShortReservationCommand {
        Objects.requireNonNull(queueKey, "Queue key is required");
    }
}

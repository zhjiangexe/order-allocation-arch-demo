package com.flowzati.archone.inventory.allocation.application.store;

import com.flowzati.archone.inventory.allocation.application.state.ReservationQueueKey;
import java.time.LocalDate;
import java.util.List;

/** Discovers bounded confirmed-operation queues and the enqueue time used for backlog-age reporting. */
public interface StockReservationBacklogStore {

    /** Scans queue identities after an exclusive cursor; null starts a new sweep. FIFO within each queue is unchanged. */
    List<ReservationQueueKey> findQueueKeysWithAvailableStock(LocalDate today, int limit, ReservationQueueKey after);
}

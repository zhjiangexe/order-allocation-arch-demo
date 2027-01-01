package com.flowzati.archone.inventory.allocation.entrypoint.schedule;

import com.flowzati.archone.inventory.allocation.application.usecase.ReservedStockCheckInteractor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 每小時檢查一次已保留的貨還夠不夠新鮮。結果只有換日時才會變，重複檢查不會多做事；不固定在半夜跑，是因為那時剛好沒開機就會漏掉一天。
 */
@Component
@ConditionalOnProperty(
        name = "archone.allocation.expiry-check-scheduler-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class ReservedStockCheckScheduler {

    private final ReservedStockCheckInteractor reservedStockCheckInteractor;

    public ReservedStockCheckScheduler(ReservedStockCheckInteractor reservedStockCheckInteractor) {
        this.reservedStockCheckInteractor = reservedStockCheckInteractor;
    }

    @Scheduled(
            initialDelayString = "${archone.allocation.expiry-check-scheduler-initial-delay-ms:60000}",
            fixedDelayString = "${archone.allocation.expiry-check-scheduler-delay-ms:3600000}")
    public void checkReservedStock() {
        reservedStockCheckInteractor.execute();
    }
}

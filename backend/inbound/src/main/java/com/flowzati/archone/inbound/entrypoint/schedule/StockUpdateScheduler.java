package com.flowzati.archone.inbound.entrypoint.schedule;

import com.flowzati.archone.inbound.application.usecase.MarkOverduePutawaysInteractor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 定期標示等太久的上架紀錄。兩種模式都執行：訊息中斷時，Temporal 的流程不會啟動，也就無法自行計時。 */
@Component
@ConditionalOnProperty(
        name = "archone.inbound.stock-update.scheduler-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class StockUpdateScheduler {

    private final MarkOverduePutawaysInteractor markOverduePutawaysInteractor;

    public StockUpdateScheduler(MarkOverduePutawaysInteractor markOverduePutawaysInteractor) {
        this.markOverduePutawaysInteractor = markOverduePutawaysInteractor;
    }

    @Scheduled(
            initialDelayString = "${archone.inbound.stock-update.attention-check-interval:1m}",
            fixedDelayString = "${archone.inbound.stock-update.attention-check-interval:1m}")
    public void markOverduePutaways() {
        markOverduePutawaysInteractor.execute();
    }
}

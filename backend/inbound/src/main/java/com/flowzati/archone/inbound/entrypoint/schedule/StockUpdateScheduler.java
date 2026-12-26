package com.flowzati.archone.inbound.entrypoint.schedule;

import com.flowzati.archone.foundation.configuration.FulfillmentOrchestrationMode;
import com.flowzati.archone.inbound.application.usecase.MarkOverduePutawaysInteractor;
import com.flowzati.archone.inbound.application.usecase.ResendPendingPutawaysInteractor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Events 模式定期檢查還沒加進庫存的上架紀錄。 */
@Component
@ConditionalOnProperty(
        name = FulfillmentOrchestrationMode.ORCHESTRATION_MODE,
        havingValue = FulfillmentOrchestrationMode.EVENTS,
        matchIfMissing = true)
@ConditionalOnProperty(
        name = "archone.inbound.stock-update.scheduler-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class StockUpdateScheduler {

    private final ResendPendingPutawaysInteractor resendPendingPutawaysInteractor;
    private final MarkOverduePutawaysInteractor markOverduePutawaysInteractor;

    public StockUpdateScheduler(
            ResendPendingPutawaysInteractor resendPendingPutawaysInteractor,
            MarkOverduePutawaysInteractor markOverduePutawaysInteractor) {
        this.resendPendingPutawaysInteractor = resendPendingPutawaysInteractor;
        this.markOverduePutawaysInteractor = markOverduePutawaysInteractor;
    }

    @Scheduled(
            initialDelayString = "${archone.inbound.stock-update.resend-interval:10m}",
            fixedDelayString = "${archone.inbound.stock-update.resend-interval:10m}")
    public void resendPendingPutaways() {
        resendPendingPutawaysInteractor.execute();
    }

    @Scheduled(
            initialDelayString = "${archone.inbound.stock-update.attention-check-interval:1m}",
            fixedDelayString = "${archone.inbound.stock-update.attention-check-interval:1m}")
    public void markOverduePutaways() {
        markOverduePutawaysInteractor.execute();
    }
}

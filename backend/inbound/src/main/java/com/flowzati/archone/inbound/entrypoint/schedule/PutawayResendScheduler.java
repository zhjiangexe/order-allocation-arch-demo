package com.flowzati.archone.inbound.entrypoint.schedule;

import com.flowzati.archone.foundation.configuration.FulfillmentOrchestrationMode;
import com.flowzati.archone.inbound.application.usecase.ResendPendingPutawaysInteractor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Events 模式定期重新發布還沒加進庫存的上架紀錄；Temporal 模式由流程自行重試。 */
@Component
@ConditionalOnProperty(
        name = FulfillmentOrchestrationMode.ORCHESTRATION_MODE,
        havingValue = FulfillmentOrchestrationMode.EVENTS,
        matchIfMissing = true)
@ConditionalOnProperty(
        name = "archone.inbound.stock-update.scheduler-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class PutawayResendScheduler {

    private final ResendPendingPutawaysInteractor resendPendingPutawaysInteractor;

    public PutawayResendScheduler(ResendPendingPutawaysInteractor resendPendingPutawaysInteractor) {
        this.resendPendingPutawaysInteractor = resendPendingPutawaysInteractor;
    }

    @Scheduled(
            initialDelayString = "${archone.inbound.stock-update.resend-interval:10m}",
            fixedDelayString = "${archone.inbound.stock-update.resend-interval:10m}")
    public void resendPendingPutaways() {
        resendPendingPutawaysInteractor.execute();
    }
}

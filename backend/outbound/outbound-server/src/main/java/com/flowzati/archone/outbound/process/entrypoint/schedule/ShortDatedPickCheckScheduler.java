package com.flowzati.archone.outbound.process.entrypoint.schedule;

import com.flowzati.archone.outbound.process.application.usecase.SwapShortDatedPicksInteractor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每小時檢查一次已放行、還沒開始揀的單。結果只有換日時才會變；不固定在半夜跑，是因為那時剛好沒開機就會漏掉一天。 */
@Component
@ConditionalOnProperty(
        name = "archone.outbound.expiry-check-scheduler-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class ShortDatedPickCheckScheduler {

    private final SwapShortDatedPicksInteractor swapShortDatedPicksInteractor;

    public ShortDatedPickCheckScheduler(SwapShortDatedPicksInteractor swapShortDatedPicksInteractor) {
        this.swapShortDatedPicksInteractor = swapShortDatedPicksInteractor;
    }

    @Scheduled(
            initialDelayString = "${archone.outbound.expiry-check-scheduler-initial-delay-ms:60000}",
            fixedDelayString = "${archone.outbound.expiry-check-scheduler-delay-ms:3600000}")
    public void checkUnstartedPicks() {
        swapShortDatedPicksInteractor.execute();
    }
}

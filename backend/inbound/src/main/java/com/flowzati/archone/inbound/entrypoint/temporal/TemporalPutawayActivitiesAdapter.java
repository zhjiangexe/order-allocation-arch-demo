package com.flowzati.archone.inbound.entrypoint.temporal;

import com.flowzati.archone.inbound.application.invocation.MarkPutawayNeedsAttentionCommand;
import com.flowzati.archone.inbound.application.invocation.MarkPutawayStockedCommand;
import com.flowzati.archone.inbound.application.usecase.MarkPutawayNeedsAttentionUsecase;
import com.flowzati.archone.inbound.application.usecase.MarkPutawayStockedUsecase;
import com.flowzati.archone.orchestration.contract.activity.inbound.MarkPutawayNeedsAttentionActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inbound.MarkPutawayStockedActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inbound.PutawayActivities;
import com.flowzati.archone.support.spring.orchestration.EnabledInTemporalMode;
import org.springframework.stereotype.Component;

/** Temporal 模式：把流程得知的結果記到上架紀錄。 */
@Component
@EnabledInTemporalMode
public final class TemporalPutawayActivitiesAdapter implements PutawayActivities {

    private final MarkPutawayStockedUsecase markPutawayStockedUsecase;
    private final MarkPutawayNeedsAttentionUsecase markPutawayNeedsAttentionUsecase;

    public TemporalPutawayActivitiesAdapter(
            MarkPutawayStockedUsecase markPutawayStockedUsecase,
            MarkPutawayNeedsAttentionUsecase markPutawayNeedsAttentionUsecase) {
        this.markPutawayStockedUsecase = markPutawayStockedUsecase;
        this.markPutawayNeedsAttentionUsecase = markPutawayNeedsAttentionUsecase;
    }

    @Override
    public void markStocked(MarkPutawayStockedActivityInput input) {
        markPutawayStockedUsecase.mark(new MarkPutawayStockedCommand(input.putawayId()));
    }

    @Override
    public void markNeedsAttention(MarkPutawayNeedsAttentionActivityInput input) {
        markPutawayNeedsAttentionUsecase.mark(
                new MarkPutawayNeedsAttentionCommand(input.putawayId(), input.startedAt()));
    }
}

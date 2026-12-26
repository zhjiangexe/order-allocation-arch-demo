package com.flowzati.archone.orchestration.contract.activity.inbound;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

/** Inbound 執行的上架紀錄 Activity contract；重複執行的結果相同。 */
@ActivityInterface
public interface PutawayActivities {

    String TASK_QUEUE = "inbound-activities";

    @ActivityMethod(name = "MarkPutawayStocked")
    void markStocked(MarkPutawayStockedActivityInput input);

    @ActivityMethod(name = "MarkPutawayNeedsAttention")
    void markNeedsAttention(MarkPutawayNeedsAttentionActivityInput input);
}

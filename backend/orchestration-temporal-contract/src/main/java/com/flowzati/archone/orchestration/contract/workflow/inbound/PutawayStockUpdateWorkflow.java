package com.flowzati.archone.orchestration.contract.workflow.inbound;

import com.flowzati.archone.orchestration.contract.workflow.inbound.invocation.PutawayStockUpdateInput;
import com.flowzati.archone.orchestration.contract.workflow.inbound.invocation.StockUpdateRequestedInput;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.util.Objects;
import java.util.UUID;

/** 一筆上架紀錄從上架完成到加進庫存；每筆各自一條流程，同一張入庫單的上架互不等待。 */
@WorkflowInterface
public interface PutawayStockUpdateWorkflow {

    String WORKFLOW_TYPE = "PutawayStockUpdateWorkflow";
    String WORKFLOW_ID_PREFIX = "putaway-stock-update/";
    String TASK_QUEUE = "putaway-stock-update-workflows";

    static String workflowId(UUID putawayId) {
        return WORKFLOW_ID_PREFIX + Objects.requireNonNull(putawayId, "Putaway ID is required");
    }

    @WorkflowMethod(name = WORKFLOW_TYPE)
    void execute(PutawayStockUpdateInput input);

    /** 要求增加庫存。和流程一起送出；人員重試時再送一次，仍在執行時不會重複執行。 */
    @SignalMethod(name = "stockUpdateRequested")
    void stockUpdateRequested(StockUpdateRequestedInput request);
}

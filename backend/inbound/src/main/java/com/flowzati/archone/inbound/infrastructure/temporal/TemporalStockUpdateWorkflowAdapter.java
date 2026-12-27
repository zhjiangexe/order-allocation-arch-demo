package com.flowzati.archone.inbound.infrastructure.temporal;

import static io.temporal.api.enums.v1.WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_ALLOW_DUPLICATE_FAILED_ONLY;

import com.flowzati.archone.inbound.application.port.StockUpdateWorkflowPort;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.entity.Putaway;
import com.flowzati.archone.orchestration.contract.workflow.inbound.PutawayStockUpdateWorkflow;
import com.flowzati.archone.orchestration.contract.workflow.inbound.invocation.PutawayStockUpdateInput;
import com.flowzati.archone.orchestration.contract.workflow.inbound.invocation.StockUpdateRequestedInput;
import io.temporal.client.BatchRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowOptions;

/** 以 Temporal Workflow 實作庫存更新流程；啟動與通知一次送出，不會只完成其中一個。 */
public class TemporalStockUpdateWorkflowAdapter implements StockUpdateWorkflowPort {

    private final WorkflowClient workflowClient;

    public TemporalStockUpdateWorkflowAdapter(WorkflowClient workflowClient) {
        this.workflowClient = workflowClient;
    }

    @Override
    public void request(InboundOrder order, Putaway putaway) {
        PutawayStockUpdateWorkflow workflow = workflowClient.newWorkflowStub(
                PutawayStockUpdateWorkflow.class,
                WorkflowOptions.newBuilder()
                        .setWorkflowId(PutawayStockUpdateWorkflow.workflowId(putaway.id()))
                        // 已成功的不再執行；被中止或失敗的可以重試。
                        .setWorkflowIdReusePolicy(WORKFLOW_ID_REUSE_POLICY_ALLOW_DUPLICATE_FAILED_ONLY)
                        .setTaskQueue(PutawayStockUpdateWorkflow.TASK_QUEUE)
                        .build());
        BatchRequest request = workflowClient.newSignalWithStartRequest();
        request.add(
                workflow::execute,
                new PutawayStockUpdateInput(
                        putaway.id(),
                        order.ownerId(),
                        order.facilityId(),
                        putaway.locationId(),
                        putaway.skuCode(),
                        putaway.inDate(),
                        putaway.expiryDate(),
                        putaway.quantity(),
                        order.id(),
                        putaway.putAway().userId()));
        request.add(workflow::stockUpdateRequested, new StockUpdateRequestedInput(putaway.stockUpdateStartedAt()));
        try {
            workflowClient.signalWithStart(request);
        } catch (WorkflowExecutionAlreadyStarted ignored) {
            // 流程已經成功結束，這是重送的訊息。
        }
    }
}

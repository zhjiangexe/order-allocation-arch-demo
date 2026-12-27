package com.flowzati.archone.orchestration.runtime.workflow.inbound;

import com.flowzati.archone.orchestration.contract.activity.inbound.MarkPutawayNeedsAttentionActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inbound.MarkPutawayStockedActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inbound.PutawayActivities;
import com.flowzati.archone.orchestration.contract.activity.inventory.ConfirmStockReceiptActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inventory.InventoryMovementActivities;
import com.flowzati.archone.orchestration.contract.workflow.inbound.PutawayStockUpdateWorkflow;
import com.flowzati.archone.orchestration.contract.workflow.inbound.invocation.PutawayStockUpdateInput;
import com.flowzati.archone.orchestration.contract.workflow.inbound.invocation.StockUpdateRequestedInput;
import com.flowzati.archone.orchestration.runtime.workflow.order.FulfillmentActivityOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.workflow.Workflow;
import java.time.Instant;

/**
 * 增加庫存，再把上架紀錄標示為已入庫存。
 *
 * <p>暫時性錯誤由 Temporal 持續重試；不可重試的錯誤不結束流程，標示需要處理後等人員重試。等太久的期限不在這裡
 * 計時：訊息中斷時流程根本不會啟動，因此由 inbound 的排程檢查。
 */
public final class PutawayStockUpdateWorkflowImpl implements PutawayStockUpdateWorkflow {

    private final InventoryMovementActivities inventoryMovementActivities = Workflow.newActivityStub(
            InventoryMovementActivities.class,
            FulfillmentActivityOptions.forTaskQueue(InventoryMovementActivities.TASK_QUEUE));
    private final PutawayActivities putawayActivities = Workflow.newActivityStub(
            PutawayActivities.class, FulfillmentActivityOptions.forTaskQueue(PutawayActivities.TASK_QUEUE));

    private Instant requestedAt = Instant.MIN;

    @Override
    public void execute(PutawayStockUpdateInput input) {
        Instant handled = Instant.MIN;
        boolean stockUpdated = false;
        while (!stockUpdated) {
            Instant previous = handled;
            Workflow.await(() -> requestedAt.isAfter(previous));
            handled = requestedAt;
            stockUpdated = confirmStockReceipt(input, handled);
        }
        putawayActivities.markStocked(new MarkPutawayStockedActivityInput(input.putawayId()));
    }

    @Override
    public void stockUpdateRequested(StockUpdateRequestedInput request) {
        if (request.startedAt().isAfter(requestedAt)) {
            requestedAt = request.startedAt();
        }
    }

    private boolean confirmStockReceipt(PutawayStockUpdateInput input, Instant startedAt) {
        try {
            inventoryMovementActivities.confirmStockReceipt(new ConfirmStockReceiptActivityInput(
                    input.putawayId(),
                    input.ownerId(),
                    input.facilityId(),
                    input.locationId(),
                    input.sku(),
                    input.inDate(),
                    input.expiryDate(),
                    input.quantity(),
                    input.inboundOrderId(),
                    input.putAwayBy()));
            return true;
        } catch (ActivityFailure failure) {
            putawayActivities.markNeedsAttention(
                    new MarkPutawayNeedsAttentionActivityInput(input.putawayId(), startedAt));
            return false;
        }
    }
}

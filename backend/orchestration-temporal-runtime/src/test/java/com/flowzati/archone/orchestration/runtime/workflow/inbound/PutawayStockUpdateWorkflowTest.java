package com.flowzati.archone.orchestration.runtime.workflow.inbound;

import static org.assertj.core.api.Assertions.assertThat;

import com.flowzati.archone.foundation.error.DomainConflictException;
import com.flowzati.archone.foundation.error.ErrorCode;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.orchestration.contract.activity.inbound.MarkPutawayNeedsAttentionActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inbound.MarkPutawayStockedActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inbound.PutawayActivities;
import com.flowzati.archone.orchestration.contract.activity.inventory.CompleteOutboundMovementsActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inventory.ConfirmStockReceiptActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inventory.InventoryMovementActivities;
import com.flowzati.archone.orchestration.contract.workflow.inbound.PutawayStockUpdateWorkflow;
import com.flowzati.archone.orchestration.contract.workflow.inbound.invocation.PutawayStockUpdateInput;
import com.flowzati.archone.orchestration.contract.workflow.inbound.invocation.StockUpdateRequestedInput;
import io.temporal.client.BatchRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.testing.WorkflowReplayer;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("上架後增加庫存的流程")
class PutawayStockUpdateWorkflowTest {

    private static final Instant STARTED = Instant.parse("2026-12-26T02:00:00Z");
    private static final Instant RETRIED = STARTED.plusSeconds(1800);

    private final PutawayStockUpdateInput input = new PutawayStockUpdateInput(
            IdGenerator.nextId(),
            IdGenerator.nextId(),
            IdGenerator.nextId(),
            IdGenerator.nextId(),
            "SKU-1",
            LocalDate.of(2026, 12, 26),
            LocalDate.of(2027, 12, 26),
            60,
            IdGenerator.nextId(),
            IdGenerator.nextId());
    private final RecordingInventory inventory = new RecordingInventory();
    private final RecordingInbound inbound = new RecordingInbound();
    private TestWorkflowEnvironment environment;

    @BeforeEach
    void setUp() {
        environment = TestWorkflowEnvironment.newInstance();
        environment
                .newWorker(PutawayStockUpdateWorkflow.TASK_QUEUE)
                .registerWorkflowImplementationTypes(PutawayStockUpdateWorkflowImpl.class);
        environment.newWorker(InventoryMovementActivities.TASK_QUEUE).registerActivitiesImplementations(inventory);
        environment.newWorker(PutawayActivities.TASK_QUEUE).registerActivitiesImplementations(inbound);
        environment.start();
    }

    @AfterEach
    void tearDown() {
        environment.close();
    }

    @Test
    @DisplayName("增加庫存後標示已入庫存；同一次要求送達兩次只執行一次")
    void updatesStockOnce() throws Exception {
        WorkflowStub workflow = start();
        workflow.signal("stockUpdateRequested", new StockUpdateRequestedInput(STARTED));

        finish(workflow);

        assertThat(inventory.receipts)
                .containsExactly(new ConfirmStockReceiptActivityInput(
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
        assertThat(inbound.stocked).containsExactly(input.putawayId());
        assertThat(inbound.needsAttention).isEmpty();
    }

    @Test
    @DisplayName("暫時失敗會自動重試，不標示需要處理")
    void retriesTemporaryFailures() throws Exception {
        inventory.failures.add(new IllegalStateException("database unavailable"));
        inventory.failures.add(new IllegalStateException("database unavailable"));

        finish(start());

        assertThat(inventory.receipts).hasSize(3);
        assertThat(inbound.stocked).containsExactly(input.putawayId());
        assertThat(inbound.needsAttention).isEmpty();
    }

    @Test
    @DisplayName("不可重試的錯誤標示需要處理並等待；人員重試後補上庫存")
    void waitsForARetryAfterAPermanentFailure() throws Exception {
        inventory.failures.add(new DomainConflictException(TestError.CONFLICT, "receipt conflict"));
        WorkflowStub workflow = start();

        assertThat(inbound.needsAttention.poll(5, TimeUnit.SECONDS))
                .isEqualTo(new MarkPutawayNeedsAttentionActivityInput(input.putawayId(), STARTED));
        workflow.signal("stockUpdateRequested", new StockUpdateRequestedInput(STARTED));
        workflow.signal("stockUpdateRequested", new StockUpdateRequestedInput(RETRIED));
        finish(workflow);

        assertThat(inventory.receipts).hasSize(2);
        assertThat(inbound.stocked).containsExactly(input.putawayId());
        assertThat(inbound.needsAttention).isEmpty();
    }

    private WorkflowStub start() {
        WorkflowClient client = environment.getWorkflowClient();
        PutawayStockUpdateWorkflow workflow = client.newWorkflowStub(
                PutawayStockUpdateWorkflow.class,
                WorkflowOptions.newBuilder()
                        .setWorkflowId(PutawayStockUpdateWorkflow.workflowId(input.putawayId()))
                        .setTaskQueue(PutawayStockUpdateWorkflow.TASK_QUEUE)
                        .build());
        BatchRequest request = client.newSignalWithStartRequest();
        request.add(workflow::execute, input);
        request.add(workflow::stockUpdateRequested, new StockUpdateRequestedInput(STARTED));
        client.signalWithStart(request);
        return WorkflowStub.fromTyped(workflow);
    }

    /** 重播已完成的紀錄，確認流程重跑時的步驟相同。 */
    private void finish(WorkflowStub workflow) throws Exception {
        workflow.getResult(10, TimeUnit.SECONDS, Void.class);
        WorkflowReplayer.replayWorkflowExecution(
                environment.getWorkflowClient().fetchHistory(PutawayStockUpdateWorkflow.workflowId(input.putawayId())),
                PutawayStockUpdateWorkflowImpl.class);
    }

    private enum TestError implements ErrorCode {
        CONFLICT;

        @Override
        public String value() {
            return "TEST_CONFLICT";
        }
    }

    private static final class RecordingInventory implements InventoryMovementActivities {

        private final BlockingQueue<RuntimeException> failures = new LinkedBlockingQueue<>();
        private final List<ConfirmStockReceiptActivityInput> receipts = new CopyOnWriteArrayList<>();

        @Override
        public void confirmStockReceipt(ConfirmStockReceiptActivityInput input) {
            receipts.add(input);
            RuntimeException failure = failures.poll();
            if (failure != null) {
                throw failure;
            }
        }

        @Override
        public void completeOutboundMovements(CompleteOutboundMovementsActivityInput input) {
            throw new UnsupportedOperationException("Putaway does not ship stock");
        }
    }

    private static final class RecordingInbound implements PutawayActivities {

        private final List<UUID> stocked = new CopyOnWriteArrayList<>();
        private final BlockingQueue<MarkPutawayNeedsAttentionActivityInput> needsAttention =
                new LinkedBlockingQueue<>();

        @Override
        public void markStocked(MarkPutawayStockedActivityInput input) {
            stocked.add(input.putawayId());
        }

        @Override
        public void markNeedsAttention(MarkPutawayNeedsAttentionActivityInput input) {
            needsAttention.add(input);
        }
    }
}

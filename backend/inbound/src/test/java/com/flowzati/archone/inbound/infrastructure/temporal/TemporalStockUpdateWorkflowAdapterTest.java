package com.flowzati.archone.inbound.infrastructure.temporal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inbound.application.invocation.RequestStockUpdateCommand;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.application.usecase.RequestStockUpdateUsecase;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.entity.Putaway;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import com.flowzati.archone.inbound.domain.valueobject.ArrivalLine;
import com.flowzati.archone.inbound.domain.valueobject.InboundOrderLine;
import com.flowzati.archone.orchestration.contract.workflow.inbound.PutawayStockUpdateWorkflow;
import com.flowzati.archone.orchestration.contract.workflow.inbound.invocation.PutawayStockUpdateInput;
import com.flowzati.archone.orchestration.contract.workflow.inbound.invocation.StockUpdateRequestedInput;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.workflow.Workflow;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("把上架紀錄交給庫存更新流程")
class TemporalStockUpdateWorkflowAdapterTest {

    private static final Instant PUT_AWAY_AT = Instant.parse("2026-12-26T02:00:00Z");
    private static final List<PutawayStockUpdateInput> FINISHED = new CopyOnWriteArrayList<>();

    private final InboundOrderStore inboundOrderStore = mock(InboundOrderStore.class);
    private final Putaway putaway = Putaway.confirmed(
            IdGenerator.nextId(),
            "SKU-1",
            IdGenerator.nextId(),
            LocalDate.of(2026, 12, 26),
            LocalDate.of(2027, 12, 26),
            100,
            new ActionStamp(PUT_AWAY_AT, null));
    private final InboundOrder order = orderWith(putaway);
    private TestWorkflowEnvironment environment;
    private RequestStockUpdateUsecase requestStockUpdateUsecase;

    @BeforeEach
    void setUp() {
        FINISHED.clear();
        environment = TestWorkflowEnvironment.newInstance();
        environment
                .newWorker(PutawayStockUpdateWorkflow.TASK_QUEUE)
                .registerWorkflowImplementationTypes(TwoRequestsWorkflow.class);
        environment.start();
        when(inboundOrderStore.findIdByPutawayId(any())).thenReturn(Optional.empty());
        when(inboundOrderStore.findIdByPutawayId(putaway.id())).thenReturn(Optional.of(order.id()));
        when(inboundOrderStore.findById(order.id())).thenReturn(Optional.of(order));
        requestStockUpdateUsecase = new RequestStockUpdateUsecase(
                inboundOrderStore, new TemporalStockUpdateWorkflowAdapter(environment.getWorkflowClient()));
    }

    @AfterEach
    void tearDown() {
        environment.close();
    }

    @Test
    @DisplayName("第一次啟動流程，之後通知同一條流程；流程成功後重送不再執行，也不失敗")
    void usesOneWorkflowPerPutaway() throws Exception {
        request();
        order.markNeedsAttention(putaway.id(), PUT_AWAY_AT, new ActionStamp(PUT_AWAY_AT, null));
        order.retryStockUpdate(putaway.id(), new ActionStamp(PUT_AWAY_AT.plusSeconds(1800), null));
        request();
        workflow().getResult(10, TimeUnit.SECONDS, Void.class);
        request();

        assertThat(FINISHED)
                .containsExactly(new PutawayStockUpdateInput(
                        putaway.id(),
                        order.ownerId(),
                        order.facilityId(),
                        putaway.locationId(),
                        "SKU-1",
                        putaway.inDate(),
                        putaway.expiryDate(),
                        100,
                        order.id(),
                        putaway.putAway().userId()));
    }

    @Test
    @DisplayName("流程被中止後，重試會重新啟動")
    void restartsATerminatedWorkflow() throws Exception {
        request();
        workflow().terminate("operator");

        request();
        order.markNeedsAttention(putaway.id(), PUT_AWAY_AT, new ActionStamp(PUT_AWAY_AT, null));
        order.retryStockUpdate(putaway.id(), new ActionStamp(PUT_AWAY_AT.plusSeconds(1800), null));
        request();

        workflow().getResult(10, TimeUnit.SECONDS, Void.class);
        assertThat(FINISHED).hasSize(1);
    }

    @Test
    @DisplayName("標示需要處理後才送達仍要處理；已入庫存或不是上架紀錄時略過")
    void skipsOnlyStockedOrUnknownPutaways() {
        requestStockUpdateUsecase.request(new RequestStockUpdateCommand(IdGenerator.nextId()));
        order.markNeedsAttention(putaway.id(), PUT_AWAY_AT, new ActionStamp(PUT_AWAY_AT, null));
        request();
        assertThat(workflow().describe().getWorkflowType()).isEqualTo(PutawayStockUpdateWorkflow.WORKFLOW_TYPE);
        workflow().terminate("test finished");

        order.confirmStocked(putaway.id(), new ActionStamp(PUT_AWAY_AT, null));
        request();
        assertThat(workflow().describe().getStatus().name()).endsWith("TERMINATED");
    }

    private void request() {
        requestStockUpdateUsecase.request(new RequestStockUpdateCommand(putaway.id()));
    }

    private WorkflowStub workflow() {
        return environment
                .getWorkflowClient()
                .newUntypedWorkflowStub(PutawayStockUpdateWorkflow.workflowId(putaway.id()));
    }

    private static InboundOrder orderWith(Putaway putaway) {
        ActionStamp stamp = new ActionStamp(PUT_AWAY_AT, null);
        UUID truck = IdGenerator.nextId();
        InboundOrder order = InboundOrder.create(
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                "PO-1",
                LocalDate.of(2026, 12, 26),
                List.of(new InboundOrderLine("SKU-1", 100)),
                null,
                stamp);
        order.confirmArrival(truck, stamp);
        order.completeInspection(truck, List.of(new ArrivalLine("SKU-1", 100, 0)), null, stamp);
        order.confirmPutaway(truck, putaway, null, IdGenerator.nextId());
        return order;
    }

    /** 收到兩次不同的要求後結束，用來分辨「通知同一條」與「另開一條」。 */
    public static final class TwoRequestsWorkflow implements PutawayStockUpdateWorkflow {

        private final List<Instant> requests = new ArrayList<>();

        @Override
        public void execute(PutawayStockUpdateInput input) {
            Workflow.await(() -> requests.size() == 2);
            FINISHED.add(input);
        }

        @Override
        public void stockUpdateRequested(StockUpdateRequestedInput request) {
            if (!requests.contains(request.startedAt())) {
                requests.add(request.startedAt());
            }
        }
    }
}

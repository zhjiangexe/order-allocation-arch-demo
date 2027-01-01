package com.flowzati.archone.orchestration.runtime.workflow.order;

import static com.flowzati.archone.orchestration.contract.workflow.order.result.OrderFulfillmentOutcome.FULFILLMENT_COMPLETED;
import static com.flowzati.archone.orchestration.contract.workflow.order.result.OrderFulfillmentOutcome.ORDER_CANCELLED;
import static com.flowzati.archone.orchestration.contract.workflow.order.result.OrderFulfillmentPhase.ALLOCATION;
import static com.flowzati.archone.orchestration.contract.workflow.order.result.OrderFulfillmentPhase.WAREHOUSE_EXECUTION;
import static io.temporal.api.enums.v1.WorkflowIdConflictPolicy.WORKFLOW_ID_CONFLICT_POLICY_FAIL;
import static io.temporal.api.enums.v1.WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignStockLocationsActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignStockLocationsActivityResult;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignStockLocationsActivityStatus;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignedStockMove;
import com.flowzati.archone.orchestration.contract.activity.inventory.CompleteOutboundMovementsActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inventory.ConfirmStockReceiptActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inventory.InventoryAllocationActivities;
import com.flowzati.archone.orchestration.contract.activity.inventory.InventoryMovementActivities;
import com.flowzati.archone.orchestration.contract.activity.inventory.RequestAllocationActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inventory.UnassignStockLocationsActivityInput;
import com.flowzati.archone.orchestration.contract.activity.ordering.CancelOrderActivityInput;
import com.flowzati.archone.orchestration.contract.activity.ordering.CancelOrderActivityResult;
import com.flowzati.archone.orchestration.contract.activity.ordering.CancelOrderActivityStatus;
import com.flowzati.archone.orchestration.contract.activity.ordering.OrderActivities;
import com.flowzati.archone.orchestration.contract.activity.ordering.RecordOrderFulfillmentActivityInput;
import com.flowzati.archone.orchestration.contract.activity.outbound.CancelShipmentActivityInput;
import com.flowzati.archone.orchestration.contract.activity.outbound.CancelShipmentActivityStatus;
import com.flowzati.archone.orchestration.contract.activity.outbound.CreatePickingWorkActivityInput;
import com.flowzati.archone.orchestration.contract.activity.outbound.HoldShipmentForStockActivityInput;
import com.flowzati.archone.orchestration.contract.activity.outbound.ReleaseToWarehouseActivityInput;
import com.flowzati.archone.orchestration.contract.activity.outbound.ReleaseToWarehouseActivityResult;
import com.flowzati.archone.orchestration.contract.activity.outbound.ShipmentActivities;
import com.flowzati.archone.orchestration.contract.workflow.order.OrderFulfillmentWorkflow;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.CancellationRequestInput;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.OrderFulfillmentInput;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.ReservedStockMove;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.ShipmentCancelledInput;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.ShipmentHandedOverToCarrierInput;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.ShipmentReleasedInput;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.ShipmentUnreleasedInput;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.StockReservationLostInput;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.StockReservedInput;
import com.flowzati.archone.orchestration.contract.workflow.order.result.CancellationRequestResult;
import com.flowzati.archone.orchestration.contract.workflow.order.result.CancellationRequestStatus;
import com.flowzati.archone.orchestration.contract.workflow.order.result.OrderFulfillmentAllocationState;
import com.flowzati.archone.orchestration.contract.workflow.order.result.OrderFulfillmentCancellationState;
import com.flowzati.archone.orchestration.contract.workflow.order.result.OrderFulfillmentPhase;
import com.flowzati.archone.orchestration.contract.workflow.order.result.ShipmentTerminalStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.failure.ApplicationFailure;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.testing.WorkflowReplayer;
import io.temporal.worker.Worker;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class OrderFulfillmentWorkflowTest {

    private static final String WORKFLOW_TASK_QUEUE = "order-fulfillment-test";

    private TestWorkflowEnvironment environment;
    private WorkflowRecording recording;

    @BeforeEach
    protected void setUp() {
        environment = TestWorkflowEnvironment.newInstance();
        recording = new WorkflowRecording();

        Worker workflowWorker = environment.newWorker(WORKFLOW_TASK_QUEUE);
        workflowWorker.registerWorkflowImplementationTypes(workflowImplementation());

        Worker orderPromisingWorker = environment.newWorker(InventoryAllocationActivities.TASK_QUEUE);
        orderPromisingWorker.registerActivitiesImplementations(
                new RecordingInventoryAllocationActivities(recording),
                new RecordingInventoryMovementActivities(recording),
                new RecordingOrderActivities(recording));

        Worker outboundWorker = environment.newWorker(ShipmentActivities.TASK_QUEUE);
        outboundWorker.registerActivitiesImplementations(new RecordingShipmentActivities(recording));

        environment.start();
    }

    @AfterEach
    protected void tearDown() {
        environment.close();
    }

    @Test
    protected void replaysCompletedFulfillmentHistoryWithoutChangingTheCommandSequence() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        recording.shipmentId = shipmentId;
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));

        StockReservedInput allocation = stockReservation(orderId, now, now.plus(Duration.ofDays(1)));
        awaitAllocationRequest();
        workflow.stockReserved(allocation);
        Instant handoverAt = now.plusSeconds(3);
        release(workflow, orderId, now());
        workflow.shipmentHandedOverToCarrier(new ShipmentHandedOverToCarrierInput(orderId, shipmentId, handoverAt));

        result.get(5, TimeUnit.SECONDS);

        assertThat(workflow.state().outcome()).isEqualTo(FULFILLMENT_COMPLETED);
        assertThat(workflow.state().stockOperationId()).isEqualTo(allocation.stockOperationId());
        assertThat(workflow.state().shipmentId()).isEqualTo(shipmentId);
        assertThat(workflow.state().allocationState()).isEqualTo(OrderFulfillmentAllocationState.COMMITTED);
        assertThat(recording.allocationRequests).hasSize(1);
        assertThat(recording.shipmentCreations).hasSize(1);
        assertThat(recording.shipmentCreations.getFirst().reservation()).isEqualTo(allocation);
        assertThat(recording.outboundCompletions).singleElement().satisfies(completion -> {
            assertThat(completion.orderId()).isEqualTo(orderId);
            assertThat(completion.stockOperationId()).isEqualTo(allocation.stockOperationId());
            assertThat(completion.shipmentId()).isEqualTo(shipmentId);
            assertThat(completion.movementIds())
                    .containsExactly(allocation.moves().getFirst().moveId());
        });
        assertThat(recording.orderCompletions).singleElement().satisfies(completion -> {
            assertThat(completion.orderId()).isEqualTo(orderId);
            assertThat(completion.shipmentId()).isEqualTo(shipmentId);
            assertThat(completion.fulfilledAt()).isEqualTo(handoverAt);
        });
        assertThat(recording.calls)
                .containsSubsequence(
                        "createShipment",
                        "assignStockLocations",
                        "createPickingWork",
                        "completeOutboundMovements",
                        "recordOrderFulfillment");
        replay(orderId);
    }

    @Test
    protected void exposesInventoryAndOrderPhasesOnlyAtTheirActivityBoundaries() throws Exception {
        UUID orderId = IdGenerator.nextId();
        Instant now = now();
        recording.shipmentCreationGate = new CountDownLatch(1);
        recording.outboundCompletionGate = new CountDownLatch(1);
        recording.orderCompletionGate = new CountDownLatch(1);
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);
        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        try {
            awaitAllocationRequest();
            workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
            awaitShipmentCreation();
            assertThat(workflow.state().phase()).isEqualTo(OrderFulfillmentPhase.WAREHOUSE_EXECUTION);
            assertThat(workflow.state().allocationState()).isEqualTo(OrderFulfillmentAllocationState.COMMITTED);
            release(workflow, orderId, now());
            workflow.shipmentHandedOverToCarrier(
                    new ShipmentHandedOverToCarrierInput(orderId, recording.shipmentId, now.plusSeconds(3)));
            assertThat(workflow.state().phase()).isEqualTo(OrderFulfillmentPhase.WAREHOUSE_EXECUTION);
            assertThat(workflow.state().shipmentTerminalStatus()).isNull();
            assertThat(recording.outboundCompletions).isEmpty();
            recording.shipmentCreationGate.countDown();

            awaitOutboundCompletion();
            assertThat(workflow.state().phase()).isEqualTo(OrderFulfillmentPhase.INVENTORY_FINALIZATION);
            assertThat(workflow.state().shipmentTerminalStatus()).isEqualTo(ShipmentTerminalStatus.HANDED_OVER);
            assertThat(recording.orderCompletionInvocations).isEmpty();
            recording.outboundCompletionGate.countDown();

            assertThat(recording.orderCompletionStarted.await(5, TimeUnit.SECONDS))
                    .isTrue();
            assertThat(workflow.state().phase()).isEqualTo(OrderFulfillmentPhase.ORDER_COMPLETION);
            assertThat(workflow.state().outcome()).isNull();
        } finally {
            recording.shipmentCreationGate.countDown();
            recording.outboundCompletionGate.countDown();
            recording.orderCompletionGate.countDown();
        }
        result.get(5, TimeUnit.SECONDS);
        assertThat(workflow.state().outcome()).isEqualTo(FULFILLMENT_COMPLETED);
        assertThat(workflow.state().phase()).isEqualTo(OrderFulfillmentPhase.FINISHED);
        replay(orderId);
    }

    @Test
    protected void retriesAnActivityWhoseUsecaseCommittedBeforeItsResponseWasLost() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        recording.shipmentId = shipmentId;
        recording.loseFirstOrderCompletionResponse.set(true);
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));

        awaitAllocationRequest();
        StockReservedInput allocation = stockReservation(orderId, now, now.plus(Duration.ofDays(1)));
        workflow.stockReserved(allocation);
        release(workflow, orderId, now());
        workflow.shipmentHandedOverToCarrier(
                new ShipmentHandedOverToCarrierInput(orderId, shipmentId, now.plusSeconds(3)));

        result.get(10, TimeUnit.SECONDS);
        assertThat(workflow.state().outcome()).isEqualTo(FULFILLMENT_COMPLETED);
        assertThat(recording.orderCompletionAttempts).hasValue(2);
        assertThat(recording.orderCompletionInvocations).hasSize(2).allSatisfy(input -> {
            assertThat(input.orderId()).isEqualTo(orderId);
            assertThat(input.shipmentId()).isEqualTo(shipmentId);
        });
        assertThat(recording.orderCompletionInvocations.get(0)).isEqualTo(recording.orderCompletionInvocations.get(1));
        // 第一次呼叫已提交業務結果；重試只讀回該結果，不能再提交一次。
        assertThat(recording.orderCompletions).hasSize(1);
    }

    @Test
    protected void keepsWaitingUntilAllocationCommitmentArrives() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        recording.shipmentId = shipmentId;
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();

        environment.sleep(Duration.ofDays(30));
        assertThat(result).isNotDone();
        assertThat(workflow.state().phase()).isEqualTo(ALLOCATION);
        assertThat(workflow.state().allocationState()).isEqualTo(OrderFulfillmentAllocationState.REQUESTED);
        assertThat(recording.shipmentCreations).isEmpty();
        assertThat(recording.outboundCompletions).isEmpty();
        assertThat(recording.orderCompletions).isEmpty();

        Instant replenishedAt = now();
        StockReservedInput allocation =
                stockReservation(orderId, replenishedAt, replenishedAt.plus(Duration.ofDays(1)));
        workflow.stockReserved(allocation);
        release(workflow, orderId, now());
        workflow.shipmentHandedOverToCarrier(
                new ShipmentHandedOverToCarrierInput(orderId, shipmentId, replenishedAt.plusSeconds(3)));

        result.get(5, TimeUnit.SECONDS);
        assertThat(workflow.state().outcome()).isEqualTo(FULFILLMENT_COMPLETED);
        assertThat(recording.shipmentCreations).hasSize(1);
    }

    @Test
    protected void acceptsAnExactReplayOfTheCommittedAllocation() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        recording.shipmentId = shipmentId;
        recording.shipmentCreationGate = new CountDownLatch(1);
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        StockReservedInput allocation = stockReservation(orderId, now, now.plus(Duration.ofDays(1)));

        workflow.stockReserved(allocation);
        awaitShipmentCreation();
        workflow.stockReserved(allocation);
        release(workflow, orderId, now());
        workflow.shipmentHandedOverToCarrier(
                new ShipmentHandedOverToCarrierInput(orderId, shipmentId, now.plusSeconds(3)));
        recording.shipmentCreationGate.countDown();

        result.get(5, TimeUnit.SECONDS);
        assertThat(workflow.state().outcome()).isEqualTo(FULFILLMENT_COMPLETED);
        assertThat(recording.shipmentCreations).hasSize(1);
    }

    @Test
    protected void failsWorkflowWhenConflictingStockReservationArrives() throws Exception {
        UUID orderId = IdGenerator.nextId();
        recording.shipmentCreationGate = new CountDownLatch(1);
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        awaitShipmentCreation();

        try {
            workflow.stockReserved(stockReservation(orderId, now.plusSeconds(1), now.plus(Duration.ofDays(1))));

            assertThatThrownBy(() -> result.get(5, TimeUnit.SECONDS))
                    .hasRootCauseInstanceOf(ApplicationFailure.class)
                    .hasStackTraceContaining("conflicting stock reservation facts");
        } finally {
            recording.shipmentCreationGate.countDown();
        }
        assertThat(recording.shipmentCreations).hasSize(1);
    }

    @Test
    protected void rejectsCancellationForAnotherOrderBeforeAcceptingUpdate() throws Exception {
        UUID orderId = IdGenerator.nextId();
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);
        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();

        assertThatThrownBy(() -> workflow.requestCancellation(new CancellationRequestInput(
                        IdGenerator.nextId(), IdGenerator.nextId(), now.plusSeconds(1), "Wrong order")))
                .hasStackTraceContaining("Cancellation request belongs to another order");
        assertThat(workflow.state().cancellationState()).isEqualTo(OrderFulfillmentCancellationState.NONE);

        workflow.requestCancellation(
                new CancellationRequestInput(IdGenerator.nextId(), orderId, now.plusSeconds(2), "Valid cancellation"));
        result.get(5, TimeUnit.SECONDS);
        assertThat(workflow.state().outcome()).isEqualTo(ORDER_CANCELLED);
    }

    @Test
    protected void cancellationUpdateExecutesOrderCancellationBeforeShipmentExists() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID requestId = IdGenerator.nextId();
        Instant now = now();
        Instant requestedAt = now.plusSeconds(1);
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();

        CancellationRequestResult ack = workflow.requestCancellation(
                new CancellationRequestInput(requestId, orderId, requestedAt, "Customer requested cancellation"));
        result.get(5, TimeUnit.SECONDS);

        assertThat(ack.status()).isEqualTo(CancellationRequestStatus.ACCEPTED);
        assertThat(workflow.state().outcome()).isEqualTo(ORDER_CANCELLED);
        assertThat(workflow.state().cancellationState()).isEqualTo(OrderFulfillmentCancellationState.ORDER_CANCELLED);
        assertThat(workflow.state().allocationState()).isEqualTo(OrderFulfillmentAllocationState.REQUESTED);
        assertThat(workflow.state().phase()).isEqualTo(OrderFulfillmentPhase.FINISHED);
        assertThat(workflow.state().cancellationRequestId()).isEqualTo(requestId);
        assertThat(workflow.state().cancelledAt()).isAfterOrEqualTo(now);
        assertThat(workflow.state().cancellationRequestedAt()).isEqualTo(requestedAt);
        assertThat(recording.orderCancellations).singleElement().satisfies(cancellation -> {
            assertThat(cancellation.requestId()).isEqualTo(requestId);
            assertThat(cancellation.orderId()).isEqualTo(orderId);
        });
        assertThat(recording.shipmentCreations).isEmpty();
        assertThat(recording.shipmentCancellations).isEmpty();
        replay(orderId);
    }

    @Test
    protected void acceptsCancellationDuringAllocationRetryButWaitsForActivitySuccess() throws Exception {
        UUID orderId = IdGenerator.nextId();
        Instant now = now();
        recording.failFirstAllocationRequest.set(true);
        recording.allocationRequestGate = new CountDownLatch(1);
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        try {
            assertThat(recording.allocationRetryStarted.await(5, TimeUnit.SECONDS))
                    .isTrue();
            CancellationRequestResult acknowledgement = workflow.requestCancellation(new CancellationRequestInput(
                    IdGenerator.nextId(), orderId, now.plusSeconds(1), "Cancel while allocation is retrying"));

            assertThat(acknowledgement.status()).isEqualTo(CancellationRequestStatus.ACCEPTED);
            assertThat(workflow.state().phase()).isEqualTo(ALLOCATION);
            assertThat(workflow.state().cancellationState()).isEqualTo(OrderFulfillmentCancellationState.REQUESTED);
            assertThat(result).isNotDone();
            assertThat(recording.orderCancellations).isEmpty();
            assertThat(recording.shipmentCreations).isEmpty();
        } finally {
            recording.allocationRequestGate.countDown();
        }

        result.get(5, TimeUnit.SECONDS);
        assertThat(workflow.state().outcome()).isEqualTo(ORDER_CANCELLED);
        assertThat(recording.allocationRequests).hasSize(2);
        assertThat(recording.allocationRequests.get(1)).isEqualTo(recording.allocationRequests.getFirst());
        assertThat(recording.orderCancellations).hasSize(1);
        assertThat(recording.shipmentCreations).isEmpty();
        replay(orderId);
    }

    @Test
    protected void rejectsConflictingCancellationContentAndPreservesTheAcceptedRequest() throws Exception {
        UUID orderId = IdGenerator.nextId();
        Instant now = now();
        recording.allocationRequestGate = new CountDownLatch(1);
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);
        var result = WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        UUID requestId = IdGenerator.nextId();
        try {
            var request = new CancellationRequestInput(requestId, orderId, now, "Customer request");
            assertThat(workflow.requestCancellation(request).status()).isEqualTo(CancellationRequestStatus.ACCEPTED);
            for (var conflicting : List.of(
                    new CancellationRequestInput(requestId, orderId, now, "changed"),
                    new CancellationRequestInput(requestId, orderId, now.plusSeconds(1), request.reason()))) {
                var conflict = workflow.requestCancellation(conflicting);
                assertThat(conflict.status()).isEqualTo(CancellationRequestStatus.CONFLICT);
                assertThat(conflict.effectiveRequestId()).isEqualTo(requestId);
                assertThat(workflow.state().cancellationState()).isEqualTo(OrderFulfillmentCancellationState.REQUESTED);
                assertThat(workflow.state().cancellationRequestedAt()).isEqualTo(now);
                assertThat(recording.orderCancellations).isEmpty();
            }
            assertThat(workflow.requestCancellation(request).status())
                    .isEqualTo(CancellationRequestStatus.ALREADY_REQUESTED);
        } finally {
            recording.allocationRequestGate.countDown();
        }
        result.get(5, TimeUnit.SECONDS);
        replay(orderId);
    }

    @Test
    protected void cancellationAfterDelayedAllocationUsesAStableEffectiveTimeOnRetry() throws Exception {
        UUID orderId = IdGenerator.nextId();
        Instant receivedAt = now().minusSeconds(120);
        Instant requestedAt = receivedAt.plusSeconds(1);
        recording.allocationRequestGate = new CountDownLatch(1);
        recording.loseFirstCancellationResponse.set(true);
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);
        var result = WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, receivedAt));
        awaitAllocationRequest();
        Instant allocationCompletedAt;
        try {
            workflow.requestCancellation(
                    new CancellationRequestInput(IdGenerator.nextId(), orderId, requestedAt, "Customer request"));
            allocationCompletedAt = now();
            // This fact can reach Ordering while the allocation Activity response is still pending.
            workflow.stockReserved(
                    stockReservation(orderId, allocationCompletedAt, allocationCompletedAt.plusSeconds(3600)));
        } finally {
            recording.allocationRequestGate.countDown();
        }
        result.get(5, TimeUnit.SECONDS);
        assertThat(recording.orderCancellations).hasSize(2);
        var cancellation = recording.orderCancellations.getFirst();
        assertThat(cancellation.cancelledAt())
                .isAfterOrEqualTo(allocationCompletedAt)
                .isAfter(requestedAt);
        assertThat(recording.orderCancellations.get(1)).isEqualTo(cancellation);
        assertThat(workflow.state().cancelledAt()).isEqualTo(cancellation.cancelledAt());
        assertThat(recording.shipmentCreations).isEmpty();
        replay(orderId);
    }

    @Test
    protected void acceptsCancellationDuringShipmentCreationRetryAndWaitsForOutboundTerminalFact() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID requestId = IdGenerator.nextId();
        Instant now = now();
        recording.failFirstShipmentCreation.set(true);
        recording.shipmentCreationGate = new CountDownLatch(1);
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        try {
            assertThat(recording.shipmentCreationRetryStarted.await(5, TimeUnit.SECONDS))
                    .isTrue();
            CancellationRequestResult acknowledgement = workflow.requestCancellation(new CancellationRequestInput(
                    requestId, orderId, now.plusSeconds(1), "Cancel while Shipment creation is retrying"));

            assertThat(acknowledgement.status()).isEqualTo(CancellationRequestStatus.ACCEPTED);
            assertThat(workflow.state().cancellationState()).isEqualTo(OrderFulfillmentCancellationState.REQUESTED);
            assertThat(workflow.state().phase()).isEqualTo(OrderFulfillmentPhase.WAREHOUSE_EXECUTION);
            assertThat(result).isNotDone();
            assertThat(recording.shipmentCancellations).isEmpty();
            assertThat(recording.orderCancellations).isEmpty();
        } finally {
            recording.shipmentCreationGate.countDown();
        }

        awaitShipmentCancellationRequest();
        assertThat(result).isNotDone();
        assertThat(workflow.state().phase()).isEqualTo(OrderFulfillmentPhase.CANCELLING);
        assertThat(recording.orderCancellations).isEmpty();
        workflow.shipmentCancelled(
                new ShipmentCancelledInput(orderId, recording.shipmentId, requestId, now.plusSeconds(5)));

        result.get(5, TimeUnit.SECONDS);
        assertThat(workflow.state().outcome()).isEqualTo(ORDER_CANCELLED);
        assertThat(recording.shipmentCreations).hasSize(2);
        assertThat(recording.shipmentCreations.get(1)).isEqualTo(recording.shipmentCreations.getFirst());
        assertThat(recording.shipmentCancellations).hasSize(1);
        assertThat(recording.orderCancellations).hasSize(1);
        assertThat(recording.outboundCompletions).isEmpty();
        replay(orderId);
    }

    @Test
    protected void failsWorkflowWhenOrderingRejectsCancellation() throws Exception {
        UUID orderId = IdGenerator.nextId();
        Instant now = now();
        recording.orderCancellationStatus = CancelOrderActivityStatus.REJECTED;
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();

        workflow.requestCancellation(new CancellationRequestInput(
                IdGenerator.nextId(), orderId, now.plusSeconds(1), "Customer requested cancellation"));

        assertThatThrownBy(() -> result.get(5, TimeUnit.SECONDS))
                .hasRootCauseInstanceOf(ApplicationFailure.class)
                .hasStackTraceContaining("ORDER_CANCELLATION_REJECTED");
        assertThat(recording.orderCancellations).hasSize(1);
        assertThat(recording.shipmentCreations).isEmpty();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void cancellationAfterOutboundRetriesLostResponsesButFailsOnRejection(boolean conflict) throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID requestId = IdGenerator.nextId();
        Instant now = now();
        recording.orderCancellationStatus =
                conflict ? CancelOrderActivityStatus.REJECTED : CancelOrderActivityStatus.CANCELLED;
        recording.loseFirstCancellationResponse.set(!conflict);
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);
        var result = WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        awaitShipmentCreation();
        workflow.requestCancellation(
                new CancellationRequestInput(requestId, orderId, now.plusSeconds(1), "Customer request"));
        awaitShipmentCancellationRequest();
        Instant cancelledAt = now.plusSeconds(2);
        workflow.shipmentCancelled(new ShipmentCancelledInput(orderId, recording.shipmentId, requestId, cancelledAt));

        if (conflict) {
            assertThatThrownBy(() -> result.get(5, TimeUnit.SECONDS))
                    .hasStackTraceContaining("ORDER_CANCELLATION_REJECTED");
            assertThat(recording.orderCancellations).hasSize(1);
            assertThat(workflow.state().outcome()).isNull();
            assertThat(workflow.state().cancellationState()).isEqualTo(OrderFulfillmentCancellationState.REQUESTED);
        } else {
            result.get(5, TimeUnit.SECONDS);
            assertThat(recording.orderCancellations).hasSize(2);
            assertThat(recording.orderCancellations.get(1)).isEqualTo(recording.orderCancellations.getFirst());
            assertThat(workflow.state().outcome()).isEqualTo(ORDER_CANCELLED);
            assertThat(workflow.state().cancelledAt()).isEqualTo(cancelledAt);
        }
        assertThat(recording.calls).doesNotContain("completeOutboundMovements", "recordOrderFulfillment");
        replay(orderId);
    }

    @Test
    protected void cancellationUpdateCancelsShipmentBeforeCancellingOrder() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        UUID requestId = IdGenerator.nextId();
        recording.shipmentId = shipmentId;
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        awaitShipmentCreation();

        workflow.requestCancellation(
                new CancellationRequestInput(requestId, orderId, now.plusSeconds(2), "Dispatch deadline policy"));
        awaitShipmentCancellationRequest();
        assertThat(result).isNotDone();
        assertThat(workflow.state().phase()).isEqualTo(OrderFulfillmentPhase.CANCELLING);
        assertThat(recording.orderCancellations).isEmpty();
        assertThat(recording.outboundCompletions).isEmpty();
        Instant cancelledAt = now.plusSeconds(5);
        workflow.shipmentCancelled(new ShipmentCancelledInput(orderId, shipmentId, requestId, cancelledAt));
        result.get(5, TimeUnit.SECONDS);

        assertThat(workflow.state().outcome()).isEqualTo(ORDER_CANCELLED);
        assertThat(recording.shipmentCancellations).hasSize(1);
        assertThat(recording.orderCancellations).hasSize(1);
        assertThat(recording.calls).containsSubsequence("requestShipmentCancellation", "cancelOrder");
        assertThat(recording.orderCancellations.getFirst().cancelledAt()).isEqualTo(cancelledAt);
        assertThat(workflow.state().shipmentTerminalStatus()).isEqualTo(ShipmentTerminalStatus.CANCELLED);
        assertThat(workflow.state().shipmentTerminalAt()).isEqualTo(cancelledAt);
        assertThat(recording.outboundCompletions).isEmpty();
        replay(orderId);
    }

    @Test
    protected void repeatedCancellationUpdateKeepsTheFirstRequestAndSubmitsOneOutboundCommand() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        UUID requestId = IdGenerator.nextId();
        recording.shipmentId = shipmentId;
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        awaitShipmentCreation();

        CancellationRequestInput request =
                new CancellationRequestInput(requestId, orderId, now.plusSeconds(2), "Customer requested cancellation");
        CancellationRequestResult first = workflow.requestCancellation(request);
        CancellationRequestResult replay = workflow.requestCancellation(request);
        CancellationRequestResult conflict = workflow.requestCancellation(
                new CancellationRequestInput(requestId, orderId, request.requestedAt(), "Changed cancellation reason"));
        assertThat(conflict.status()).isEqualTo(CancellationRequestStatus.CONFLICT);
        assertThat(conflict.effectiveRequestId()).isEqualTo(requestId);
        awaitShipmentCancellationRequest();

        assertThat(first.status()).isEqualTo(CancellationRequestStatus.ACCEPTED);
        assertThat(replay.status()).isEqualTo(CancellationRequestStatus.ALREADY_REQUESTED);
        assertThat(replay.effectiveRequestId()).isEqualTo(requestId);
        assertThat(recording.shipmentCancellations).hasSize(1);
        assertThat(recording.shipmentCancellations.getFirst().reason()).isEqualTo(request.reason());

        workflow.shipmentCancelled(new ShipmentCancelledInput(orderId, shipmentId, requestId, now.plusSeconds(5)));
        result.get(5, TimeUnit.SECONDS);
        assertThat(workflow.state().outcome()).isEqualTo(ORDER_CANCELLED);
        assertThat(recording.orderCancellations).hasSize(1);
    }

    @Test
    protected void rejectsShipmentCancellationFromAnotherCancellationRequest() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        UUID requestId = IdGenerator.nextId();
        recording.shipmentId = shipmentId;
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        awaitShipmentCreation();
        workflow.requestCancellation(
                new CancellationRequestInput(requestId, orderId, now.plusSeconds(2), "Dispatch deadline policy"));
        awaitShipmentCancellationRequest();

        workflow.shipmentCancelled(
                new ShipmentCancelledInput(orderId, shipmentId, IdGenerator.nextId(), now.plusSeconds(5)));

        assertThatThrownBy(() -> result.get(5, TimeUnit.SECONDS))
                .hasRootCauseInstanceOf(ApplicationFailure.class)
                .hasStackTraceContaining("unknown Workflow cancellation request");
        assertThat(recording.orderCancellations).isEmpty();
    }

    @Test
    protected void cancellationDuringShipmentCreationUsesOutboundDecisionAfterShipmentExists() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        UUID requestId = IdGenerator.nextId();
        recording.shipmentId = shipmentId;
        recording.shipmentCreationGate = new CountDownLatch(1);
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        awaitShipmentCreation();

        workflow.requestCancellation(new CancellationRequestInput(
                requestId, orderId, now.plusSeconds(2), "Customer requested cancellation"));
        assertThat(result).isNotDone();

        recording.shipmentCreationGate.countDown();
        awaitShipmentCancellationRequest();
        workflow.shipmentCancelled(new ShipmentCancelledInput(orderId, shipmentId, requestId, now.plusSeconds(5)));

        result.get(5, TimeUnit.SECONDS);
        assertThat(workflow.state().outcome()).isEqualTo(ORDER_CANCELLED);
        assertThat(recording.calls).containsSubsequence("createShipment", "requestShipmentCancellation", "cancelOrder");
    }

    @Test
    protected void carrierHandoverDuringShipmentCreationWinsWithoutSubmittingCancellation() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        UUID requestId = IdGenerator.nextId();
        recording.shipmentId = shipmentId;
        recording.shipmentCreationGate = new CountDownLatch(1);
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        awaitShipmentCreation();

        CancellationRequestResult acknowledgement = workflow.requestCancellation(new CancellationRequestInput(
                requestId, orderId, now.plusSeconds(2), "Customer requested cancellation"));
        release(workflow, orderId, now());
        workflow.shipmentHandedOverToCarrier(
                new ShipmentHandedOverToCarrierInput(orderId, shipmentId, now.plusSeconds(3)));
        recording.shipmentCreationGate.countDown();

        assertThat(acknowledgement.status()).isEqualTo(CancellationRequestStatus.ACCEPTED);
        result.get(5, TimeUnit.SECONDS);
        assertThat(workflow.state().outcome()).isEqualTo(FULFILLMENT_COMPLETED);
        assertThat(recording.shipmentCancellations).isEmpty();
        assertThat(recording.orderCancellations).isEmpty();
        assertThat(recording.outboundCompletions).hasSize(1);
        assertThat(recording.orderCompletions).hasSize(1);
    }

    @Test
    protected void failsWorkflowWhenAnEarlyTerminalSignalBelongsToAnotherShipment() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        recording.shipmentId = shipmentId;
        recording.shipmentCreationGate = new CountDownLatch(1);
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        awaitShipmentCreation();

        release(workflow, orderId, now());
        workflow.shipmentHandedOverToCarrier(
                new ShipmentHandedOverToCarrierInput(orderId, IdGenerator.nextId(), now.plusSeconds(3)));
        recording.shipmentCreationGate.countDown();

        assertThatThrownBy(() -> result.get(5, TimeUnit.SECONDS))
                .hasRootCauseInstanceOf(ApplicationFailure.class)
                .hasStackTraceContaining("different Shipment before creation completed");
        assertThat(recording.shipmentCancellations).isEmpty();
        assertThat(recording.outboundCompletions).isEmpty();
        assertThat(recording.orderCompletions).isEmpty();
    }

    @Test
    protected void continuesFulfillmentWhenCarrierHandoverWinsCancellationRace() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        UUID requestId = IdGenerator.nextId();
        recording.shipmentId = shipmentId;
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        awaitShipmentCreation();
        workflow.requestCancellation(new CancellationRequestInput(
                requestId, orderId, now.plusSeconds(2), "Customer requested cancellation"));
        awaitShipmentCancellationRequest();

        release(workflow, orderId, now());
        workflow.shipmentHandedOverToCarrier(
                new ShipmentHandedOverToCarrierInput(orderId, shipmentId, now.plusSeconds(3)));

        result.get(5, TimeUnit.SECONDS);
        assertThat(workflow.state().outcome()).isEqualTo(FULFILLMENT_COMPLETED);
        assertThat(workflow.state().cancellationState()).isEqualTo(OrderFulfillmentCancellationState.REQUESTED);
        assertThat(workflow.state().shipmentTerminalStatus()).isEqualTo(ShipmentTerminalStatus.HANDED_OVER);
        assertThat(workflow.state().shipmentTerminalAt()).isEqualTo(now.plusSeconds(3));
        assertThat(recording.orderCancellations).isEmpty();
        assertThat(recording.outboundCompletions).hasSize(1);
        assertThat(recording.orderCompletions).hasSize(1);
    }

    @Test
    protected void rejectsCancellationAfterHandoverWhileFulfillmentActivitiesAreStillRunning() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        recording.shipmentId = shipmentId;
        recording.outboundCompletionGate = new CountDownLatch(1);
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        awaitShipmentCreation();
        release(workflow, orderId, now());
        workflow.shipmentHandedOverToCarrier(
                new ShipmentHandedOverToCarrierInput(orderId, shipmentId, now.plusSeconds(3)));
        awaitOutboundCompletion();

        try {
            assertThat(workflow.state().phase()).isEqualTo(OrderFulfillmentPhase.INVENTORY_FINALIZATION);
            CancellationRequestResult acknowledgement = workflow.requestCancellation(new CancellationRequestInput(
                    IdGenerator.nextId(), orderId, now.plusSeconds(4), "Customer requested cancellation"));

            assertThat(acknowledgement.status()).isEqualTo(CancellationRequestStatus.REJECTED);
            assertThat(workflow.state().cancellationState()).isEqualTo(OrderFulfillmentCancellationState.NONE);
            assertThat(recording.shipmentCancellations).isEmpty();
            assertThat(recording.orderCancellations).isEmpty();
        } finally {
            recording.outboundCompletionGate.countDown();
        }

        result.get(5, TimeUnit.SECONDS);
        assertThat(workflow.state().outcome()).isEqualTo(FULFILLMENT_COMPLETED);
        assertThat(recording.orderCompletions).hasSize(1);
    }

    @Test
    protected void waitsPastDispatchByUntilCancellationCommandArrives() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        recording.shipmentId = shipmentId;
        Instant now = now();
        Instant dispatchBy = now.plus(Duration.ofHours(1));
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);
        StockReservedInput allocation = stockReservation(orderId, now, dispatchBy);

        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(allocation);
        awaitShipmentCreation();

        environment.sleep(Duration.ofHours(2));
        assertThat(workflow.state().phase()).isEqualTo(WAREHOUSE_EXECUTION);
        assertThat(workflow.state().shipmentTerminalStatus()).isNull();
        assertThat(workflow.state().shipmentTerminalAt()).isNull();
        assertThat(result).isNotDone();

        UUID requestId = IdGenerator.nextId();
        Instant requestedAt = dispatchBy.plus(Duration.ofHours(1));
        workflow.requestCancellation(
                new CancellationRequestInput(requestId, orderId, requestedAt, "Dispatch deadline policy"));
        awaitShipmentCancellationRequest();
        Instant cancelledAt = requestedAt.plusSeconds(30);
        workflow.shipmentCancelled(new ShipmentCancelledInput(orderId, shipmentId, requestId, cancelledAt));
        result.get(5, TimeUnit.SECONDS);

        assertThat(workflow.state().outcome()).isEqualTo(ORDER_CANCELLED);
        assertThat(workflow.state().cancelledAt()).isEqualTo(cancelledAt);
        assertThat(recording.shipmentCreations).hasSize(1);
        assertThat(recording.shipmentCancellations).hasSize(1);
        assertThat(recording.orderCancellations).hasSize(1);
        assertThat(recording.outboundCompletions).isEmpty();
        assertThat(recording.orderCompletions).isEmpty();
    }

    @Test
    protected void assignsLocationsOnlyAfterRelease() throws Exception {
        UUID orderId = IdGenerator.nextId();
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);
        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        StockReservedInput reservation = stockReservation(orderId, now, now.plus(Duration.ofDays(1)));
        workflow.stockReserved(reservation);
        awaitShipmentCreation();

        environment.sleep(Duration.ofDays(1));
        assertThat(recording.calls).doesNotContain("assignStockLocations", "createPickingWork");

        Instant releasedAt = now();
        release(workflow, orderId, releasedAt);
        release(workflow, orderId, releasedAt);
        awaitCall("createPickingWork");
        release(workflow, orderId, releasedAt);
        assertThat(recording.pickingWorks).singleElement().satisfies(work -> {
            assertThat(work.stockOperationId()).isEqualTo(reservation.stockOperationId());
            assertThat(work.waveId()).isEqualTo(waveId(releasedAt));
            assertThat(work.moves()).containsExactlyElementsOf(recording.assignedMoves);
        });

        workflow.shipmentHandedOverToCarrier(
                new ShipmentHandedOverToCarrierInput(orderId, recording.shipmentId, now().plusSeconds(3)));
        result.get(5, TimeUnit.SECONDS);
        assertThat(recording.calls).containsOnlyOnce("assignStockLocations", "createPickingWork");
        replay(orderId);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void holdsTheShipmentAndStartsAgainAfterStockIsReservedAgain(boolean reservedBeforeHoldCompletes) throws Exception {
        UUID orderId = IdGenerator.nextId();
        Instant now = now();
        recording.shortages.set(1);
        recording.holdGate = new CountDownLatch(reservedBeforeHoldCompletes ? 1 : 0);
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);
        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        StockReservedInput first = stockReservation(orderId, now, now.plus(Duration.ofDays(1)));
        workflow.stockReserved(first);
        release(workflow, orderId, now.plusSeconds(1));
        awaitCall("holdShipmentForStock");
        assertThat(workflow.state().allocationState()).isEqualTo(OrderFulfillmentAllocationState.REQUESTED);

        StockReservedInput again = new StockReservedInput(
                first.stockOperationId(),
                orderId,
                first.ownerId(),
                first.facilityId(),
                first.moves(),
                first.dispatchBy(),
                first.releasePriority(),
                now.plusSeconds(60));
        workflow.stockReserved(again);
        recording.holdGate.countDown();
        release(workflow, orderId, now.plusSeconds(70));
        awaitCall("createPickingWork");
        workflow.shipmentHandedOverToCarrier(
                new ShipmentHandedOverToCarrierInput(orderId, recording.shipmentId, now.plusSeconds(80)));
        result.get(5, TimeUnit.SECONDS);

        assertThat(recording.shipmentCreations)
                .extracting(ReleaseToWarehouseActivityInput::reservation)
                .containsExactly(first, again);
        assertThat(recording.calls)
                .containsSubsequence(
                        "createShipment",
                        "assignStockLocations",
                        "holdShipmentForStock",
                        "createShipment",
                        "assignStockLocations",
                        "createPickingWork");
        assertThat(workflow.state().outcome()).isEqualTo(FULFILLMENT_COMPLETED);
        replay(orderId);
    }

    @Test
    protected void unassignsLocationsWhenUnreleasedAndAssignsAgainOnTheNextRelease() throws Exception {
        UUID orderId = IdGenerator.nextId();
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);
        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        awaitShipmentCreation();
        Instant firstRelease = now.plusSeconds(1);
        release(workflow, orderId, firstRelease);
        awaitCall("createPickingWork");

        unrelease(workflow, orderId, firstRelease, now.plusSeconds(10));
        unrelease(workflow, orderId, firstRelease, now.plusSeconds(10));
        awaitCall("unassignStockLocations");
        environment.sleep(Duration.ofHours(1));
        assertThat(recording.calls)
                .as("收回後等人重新放行，不會自己再指定儲位")
                .containsOnlyOnce("assignStockLocations", "createPickingWork", "unassignStockLocations");

        Instant secondRelease = now.plusSeconds(20);
        release(workflow, orderId, firstRelease);
        release(workflow, orderId, secondRelease);
        awaitCalls("createPickingWork", 2);
        workflow.shipmentHandedOverToCarrier(
                new ShipmentHandedOverToCarrierInput(orderId, recording.shipmentId, now.plusSeconds(30)));
        result.get(5, TimeUnit.SECONDS);

        assertThat(recording.calls)
                .filteredOn(call -> call.contains("StockLocations") || call.equals("createPickingWork"))
                .containsExactly(
                        "assignStockLocations",
                        "createPickingWork",
                        "unassignStockLocations",
                        "assignStockLocations",
                        "createPickingWork");
        assertThat(recording.pickingWorks)
                .extracting(CreatePickingWorkActivityInput::waveId)
                .containsExactly(waveId(firstRelease), waveId(secondRelease));
        assertThat(recording.shipmentCreations).as("出貨單沒有重新建立").hasSize(1);
        assertThat(workflow.state().outcome()).isEqualTo(FULFILLMENT_COMPLETED);
        replay(orderId);
    }

    @Test
    protected void unassignsLocationsDecidedWhileTheShipmentWasBeingUnreleased() throws Exception {
        UUID orderId = IdGenerator.nextId();
        Instant now = now();
        recording.assignmentGate = new CountDownLatch(1);
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);
        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        Instant firstRelease = now.plusSeconds(1);
        release(workflow, orderId, firstRelease);
        awaitCall("assignStockLocations");
        try {
            unrelease(workflow, orderId, firstRelease, now.plusSeconds(2));
        } finally {
            recording.assignmentGate.countDown();
        }
        awaitCall("unassignStockLocations");

        Instant secondRelease = now.plusSeconds(20);
        release(workflow, orderId, secondRelease);
        awaitCalls("createPickingWork", 2);
        workflow.shipmentHandedOverToCarrier(
                new ShipmentHandedOverToCarrierInput(orderId, recording.shipmentId, now.plusSeconds(30)));
        result.get(5, TimeUnit.SECONDS);

        // 第一份結果仍會送給 Outbound，由它依波次判斷不建立揀貨工作；流程負責把儲位拿掉。
        assertThat(recording.pickingWorks)
                .extracting(CreatePickingWorkActivityInput::waveId)
                .containsExactly(waveId(firstRelease), waveId(secondRelease));
        assertThat(recording.calls).containsOnlyOnce("unassignStockLocations");
        replay(orderId);
    }

    @Test
    protected void ignoresAReleaseThatWasUnreleasedBeforeTheShipmentWasReady() throws Exception {
        UUID orderId = IdGenerator.nextId();
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);
        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        Instant firstRelease = now.plusSeconds(1);
        release(workflow, orderId, firstRelease);
        unrelease(workflow, orderId, firstRelease, now.plusSeconds(2));
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        awaitShipmentCreation();
        environment.sleep(Duration.ofHours(1));
        assertThat(recording.calls).doesNotContain("assignStockLocations", "unassignStockLocations");

        Instant secondRelease = now.plusSeconds(20);
        release(workflow, orderId, secondRelease);
        awaitCall("createPickingWork");
        workflow.shipmentHandedOverToCarrier(
                new ShipmentHandedOverToCarrierInput(orderId, recording.shipmentId, now.plusSeconds(30)));
        result.get(5, TimeUnit.SECONDS);

        assertThat(recording.pickingWorks)
                .extracting(CreatePickingWorkActivityInput::waveId)
                .containsExactly(waveId(secondRelease));
        assertThat(recording.calls).doesNotContain("unassignStockLocations");
        replay(orderId);
    }

    @Test
    protected void cancelsAShipmentThatWaitsForStock() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID requestId = IdGenerator.nextId();
        Instant now = now();
        recording.shortages.set(1);
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);
        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        release(workflow, orderId, now.plusSeconds(1));
        awaitCall("holdShipmentForStock");

        workflow.requestCancellation(
                new CancellationRequestInput(requestId, orderId, now.plusSeconds(2), "Customer request"));
        awaitShipmentCancellationRequest();
        workflow.shipmentCancelled(
                new ShipmentCancelledInput(orderId, recording.shipmentId, requestId, now.plusSeconds(3)));
        result.get(5, TimeUnit.SECONDS);

        assertThat(workflow.state().outcome()).isEqualTo(ORDER_CANCELLED);
        assertThat(recording.calls).doesNotContain("createPickingWork");
        replay(orderId);
    }

    /** 每天檢查時貨不夠：還沒放行就停下來；重新保留以前送出、晚到的放行不算，之後放行照常進行。 */
    @Test
    protected void holdsAnUnreleasedShipmentWhenItsReservationIsLost() throws Exception {
        UUID orderId = IdGenerator.nextId();
        Instant now = now();
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);
        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        StockReservedInput first = stockReservation(orderId, now, now.plus(Duration.ofDays(1)));
        workflow.stockReserved(first);
        awaitShipmentCreation();

        workflow.stockReservationLost(
                new StockReservationLostInput(first.stockOperationId(), orderId, now.plusSeconds(10)));
        awaitCall("holdShipmentForStock");
        assertThat(workflow.state().allocationState()).isEqualTo(OrderFulfillmentAllocationState.REQUESTED);

        release(workflow, orderId, now.plusSeconds(9));
        workflow.stockReserved(new StockReservedInput(
                first.stockOperationId(),
                orderId,
                first.ownerId(),
                first.facilityId(),
                first.moves(),
                first.dispatchBy(),
                first.releasePriority(),
                now.plusSeconds(60)));
        awaitCalls("createShipment", 2);
        environment.sleep(Duration.ofHours(1));
        assertThat(recording.calls).doesNotContain("assignStockLocations");

        // 同一次失效的通知晚到，不影響重新保留的結果。
        workflow.stockReservationLost(
                new StockReservationLostInput(first.stockOperationId(), orderId, now.plusSeconds(10)));
        release(workflow, orderId, now.plusSeconds(70));
        awaitCall("createPickingWork");
        workflow.shipmentHandedOverToCarrier(
                new ShipmentHandedOverToCarrierInput(orderId, recording.shipmentId, now.plusSeconds(80)));
        result.get(5, TimeUnit.SECONDS);

        assertThat(recording.pickingWorks)
                .extracting(CreatePickingWorkActivityInput::waveId)
                .containsExactly(waveId(now.plusSeconds(70)));
        assertThat(recording.calls).containsOnlyOnce("holdShipmentForStock", "assignStockLocations");
        replay(orderId);
    }

    @Test
    protected void cancellationDuringLocationAssignmentStillCancelsTheShipment() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID requestId = IdGenerator.nextId();
        Instant now = now();
        recording.assignmentGate = new CountDownLatch(1);
        OrderFulfillmentWorkflow workflow = newWorkflow(orderId);
        CompletableFuture<Void> result =
                WorkflowClient.execute(workflow::execute, new OrderFulfillmentInput(orderId, now));
        awaitAllocationRequest();
        workflow.stockReserved(stockReservation(orderId, now, now.plus(Duration.ofDays(1))));
        release(workflow, orderId, now.plusSeconds(1));
        awaitCall("assignStockLocations");
        try {
            workflow.requestCancellation(
                    new CancellationRequestInput(requestId, orderId, now.plusSeconds(2), "Customer request"));
            assertThat(recording.shipmentCancellations).isEmpty();
        } finally {
            recording.assignmentGate.countDown();
        }
        awaitShipmentCancellationRequest();
        workflow.shipmentCancelled(
                new ShipmentCancelledInput(orderId, recording.shipmentId, requestId, now.plusSeconds(3)));
        result.get(5, TimeUnit.SECONDS);

        assertThat(workflow.state().outcome()).isEqualTo(ORDER_CANCELLED);
        assertThat(recording.calls)
                .containsSubsequence("assignStockLocations", "requestShipmentCancellation", "cancelOrder");
        replay(orderId);
    }

    /** 每個放行時間對應一個波次：同一個時間重送就是同一次放行。 */
    private void release(OrderFulfillmentWorkflow workflow, UUID orderId, Instant releasedAt) {
        workflow.shipmentReleased(
                new ShipmentReleasedInput(orderId, recording.shipmentId, waveId(releasedAt), releasedAt));
    }

    private void unrelease(OrderFulfillmentWorkflow workflow, UUID orderId, Instant releasedAt, Instant unreleasedAt) {
        workflow.shipmentUnreleased(
                new ShipmentUnreleasedInput(orderId, recording.shipmentId, waveId(releasedAt), unreleasedAt));
    }

    private static UUID waveId(Instant releasedAt) {
        return UUID.nameUUIDFromBytes(releasedAt.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private void awaitCalls(String call, int times) {
        org.awaitility.Awaitility.await()
                .atMost(Duration.ofSeconds(5))
                .untilAsserted(() ->
                        assertThat(recording.calls).filteredOn(call::equals).hasSize(times));
    }

    private void awaitCall(String call) {
        org.awaitility.Awaitility.await()
                .atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> assertThat(recording.calls).contains(call));
    }

    private OrderFulfillmentWorkflow newWorkflow(UUID orderId) {
        return environment
                .getWorkflowClient()
                .newWorkflowStub(
                        OrderFulfillmentWorkflow.class,
                        WorkflowOptions.newBuilder()
                                .setWorkflowId(OrderFulfillmentWorkflow.workflowId(orderId))
                                .setWorkflowIdConflictPolicy(WORKFLOW_ID_CONFLICT_POLICY_FAIL)
                                .setWorkflowIdReusePolicy(WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE)
                                .setTaskQueue(WORKFLOW_TASK_QUEUE)
                                .build());
    }

    /** Replays history produced by this implementation; this is not an older-version compatibility fixture. */
    private void replay(UUID orderId) throws Exception {
        WorkflowReplayer.replayWorkflowExecution(
                environment.getWorkflowClient().fetchHistory(OrderFulfillmentWorkflow.workflowId(orderId)),
                workflowImplementation());
    }

    protected Class<? extends OrderFulfillmentWorkflow> workflowImplementation() {
        return OrderFulfillmentWorkflowImpl.class;
    }

    private Instant now() {
        return Instant.ofEpochMilli(environment.currentTimeMillis());
    }

    private void awaitAllocationRequest() throws InterruptedException {
        assertThat(recording.allocationRequested.await(5, TimeUnit.SECONDS)).isTrue();
    }

    private void awaitShipmentCreation() throws InterruptedException {
        assertThat(recording.shipmentCreated.await(5, TimeUnit.SECONDS)).isTrue();
    }

    private void awaitShipmentCancellationRequest() throws InterruptedException {
        assertThat(recording.shipmentCancellationDecided.await(5, TimeUnit.SECONDS))
                .isTrue();
    }

    private void awaitOutboundCompletion() throws InterruptedException {
        assertThat(recording.outboundCompletionStarted.await(5, TimeUnit.SECONDS))
                .isTrue();
    }

    private static StockReservedInput stockReservation(UUID orderId, Instant reservedAt, Instant dispatchBy) {
        return new StockReservedInput(
                IdGenerator.nextId(),
                orderId,
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                List.of(new ReservedStockMove(IdGenerator.nextId(), IdGenerator.nextId(), "SKU-1", 2)),
                dispatchBy,
                50,
                reservedAt);
    }

    private static final class WorkflowRecording {
        private volatile UUID shipmentId = IdGenerator.nextId();
        private volatile CountDownLatch allocationRequestGate = new CountDownLatch(0);
        private volatile CountDownLatch shipmentCreationGate = new CountDownLatch(0);
        private volatile CountDownLatch assignmentGate = new CountDownLatch(0);
        private volatile CountDownLatch holdGate = new CountDownLatch(0);
        private final AtomicInteger shortages = new AtomicInteger();
        private final List<AssignedStockMove> assignedMoves = List.of(
                new AssignedStockMove(IdGenerator.nextId(), IdGenerator.nextId(), "SKU-1", IdGenerator.nextId(), 2));
        private final List<CreatePickingWorkActivityInput> pickingWorks = new CopyOnWriteArrayList<>();
        private volatile CountDownLatch outboundCompletionGate = new CountDownLatch(0);
        private volatile CountDownLatch orderCompletionGate = new CountDownLatch(0);
        private final CountDownLatch orderCompletionStarted = new CountDownLatch(1);
        private final CountDownLatch allocationRequested = new CountDownLatch(1);
        private final CountDownLatch allocationRetryStarted = new CountDownLatch(1);
        private final CountDownLatch shipmentCreationRetryStarted = new CountDownLatch(1);
        private final CountDownLatch shipmentCreated = new CountDownLatch(1);
        private final CountDownLatch shipmentCancellationDecided = new CountDownLatch(1);
        private final CountDownLatch outboundCompletionStarted = new CountDownLatch(1);
        private final List<String> calls = new CopyOnWriteArrayList<>();
        private final List<RequestAllocationActivityInput> allocationRequests = new CopyOnWriteArrayList<>();
        private final List<ReleaseToWarehouseActivityInput> shipmentCreations = new CopyOnWriteArrayList<>();
        private final List<CancelShipmentActivityInput> shipmentCancellations = new CopyOnWriteArrayList<>();
        private final List<CompleteOutboundMovementsActivityInput> outboundCompletions = new CopyOnWriteArrayList<>();
        private final List<RecordOrderFulfillmentActivityInput> orderCompletions = new CopyOnWriteArrayList<>();
        private final List<RecordOrderFulfillmentActivityInput> orderCompletionInvocations =
                new CopyOnWriteArrayList<>();
        private final List<CancelOrderActivityInput> orderCancellations = new CopyOnWriteArrayList<>();
        private final AtomicInteger orderCompletionAttempts = new AtomicInteger();
        private final AtomicBoolean orderCompletionCommitted = new AtomicBoolean();
        private final AtomicBoolean loseFirstCancellationResponse = new AtomicBoolean();
        private final AtomicBoolean loseFirstOrderCompletionResponse = new AtomicBoolean();
        private final AtomicBoolean failFirstAllocationRequest = new AtomicBoolean();
        private final AtomicBoolean failFirstShipmentCreation = new AtomicBoolean();
        private volatile CancelOrderActivityStatus orderCancellationStatus = CancelOrderActivityStatus.CANCELLED;
        private volatile CancelShipmentActivityStatus shipmentCancellationStatus =
                CancelShipmentActivityStatus.ACCEPTED;
    }

    private record RecordingInventoryAllocationActivities(WorkflowRecording recording)
            implements InventoryAllocationActivities {

        @Override
        public void requestAllocation(RequestAllocationActivityInput input) {
            recording.calls.add("requestAllocation");
            recording.allocationRequests.add(input);
            recording.allocationRequested.countDown();
            if (recording.failFirstAllocationRequest.compareAndSet(true, false)) {
                throw new IllegalStateException("Allocation service is temporarily unavailable");
            }
            if (recording.allocationRequests.size() > 1) {
                recording.allocationRetryStarted.countDown();
            }
            try {
                if (!recording.allocationRequestGate.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to complete allocation request");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Allocation request was interrupted", exception);
            }
        }

        @Override
        public AssignStockLocationsActivityResult assignStockLocations(AssignStockLocationsActivityInput input) {
            recording.calls.add("assignStockLocations");
            awaitGate(recording.assignmentGate);
            if (recording.shortages.getAndUpdate(count -> Math.max(0, count - 1)) > 0) {
                return new AssignStockLocationsActivityResult(
                        AssignStockLocationsActivityStatus.WAITING_FOR_STOCK, List.of());
            }
            return new AssignStockLocationsActivityResult(
                    AssignStockLocationsActivityStatus.ASSIGNED, recording.assignedMoves);
        }

        @Override
        public void unassignStockLocations(UnassignStockLocationsActivityInput input) {
            recording.calls.add("unassignStockLocations");
        }
    }

    private static void awaitGate(CountDownLatch gate) {
        try {
            if (!gate.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for the test gate");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Activity was interrupted", exception);
        }
    }

    private record RecordingInventoryMovementActivities(WorkflowRecording recording)
            implements InventoryMovementActivities {

        @Override
        public void completeOutboundMovements(CompleteOutboundMovementsActivityInput input) {
            recording.calls.add("completeOutboundMovements");
            recording.outboundCompletions.add(input);
            recording.outboundCompletionStarted.countDown();
            try {
                if (!recording.outboundCompletionGate.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to complete outbound movements");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Outbound completion was interrupted", exception);
            }
        }

        @Override
        public void confirmStockReceipt(ConfirmStockReceiptActivityInput input) {
            throw new UnsupportedOperationException("Order fulfillment does not receive stock");
        }
    }

    private record RecordingOrderActivities(WorkflowRecording recording) implements OrderActivities {

        @Override
        public void recordOrderFulfillment(RecordOrderFulfillmentActivityInput input) {
            recording.calls.add("recordOrderFulfillment");
            recording.orderCompletionAttempts.incrementAndGet();
            recording.orderCompletionInvocations.add(input);
            recording.orderCompletionStarted.countDown();
            try {
                if (!recording.orderCompletionGate.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to complete Order fulfillment");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Order fulfillment was interrupted", exception);
            }
            if (recording.orderCompletionCommitted.compareAndSet(false, true)) {
                recording.orderCompletions.add(input);
            }
            if (recording.loseFirstOrderCompletionResponse.compareAndSet(true, false)) {
                throw new IllegalStateException("Activity response was lost after the Usecase committed");
            }
        }

        @Override
        public CancelOrderActivityResult cancelOrder(CancelOrderActivityInput input) {
            recording.calls.add("cancelOrder");
            recording.orderCancellations.add(input);
            if (recording.loseFirstCancellationResponse.compareAndSet(true, false)) {
                throw new IllegalStateException("Cancellation response lost after commit");
            }
            return new CancelOrderActivityResult(input.orderId(), recording.orderCancellationStatus);
        }
    }

    private record RecordingShipmentActivities(WorkflowRecording recording) implements ShipmentActivities {

        @Override
        public ReleaseToWarehouseActivityResult releaseToWarehouse(ReleaseToWarehouseActivityInput input) {
            recording.calls.add("createShipment");
            recording.shipmentCreations.add(input);
            recording.shipmentCreated.countDown();
            if (recording.failFirstShipmentCreation.compareAndSet(true, false)) {
                throw new IllegalStateException("Shipment service is temporarily unavailable");
            }
            if (recording.shipmentCreations.size() > 1) {
                recording.shipmentCreationRetryStarted.countDown();
            }
            try {
                if (!recording.shipmentCreationGate.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to complete Shipment creation");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Shipment creation was interrupted", exception);
            }
            return new ReleaseToWarehouseActivityResult(recording.shipmentId);
        }

        @Override
        public void createPickingWork(CreatePickingWorkActivityInput input) {
            recording.pickingWorks.add(input);
            recording.calls.add("createPickingWork");
        }

        @Override
        public void holdShipmentForStock(HoldShipmentForStockActivityInput input) {
            recording.calls.add("holdShipmentForStock");
            awaitGate(recording.holdGate);
        }

        @Override
        public CancelShipmentActivityStatus requestShipmentCancellation(CancelShipmentActivityInput input) {
            recording.calls.add("requestShipmentCancellation");
            recording.shipmentCancellations.add(input);
            recording.shipmentCancellationDecided.countDown();
            return recording.shipmentCancellationStatus;
        }
    }
}

package com.flowzati.archone.orchestration.runtime.workflow.order;

import com.flowzati.archone.orchestration.contract.activity.inventory.AssignStockLocationsActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignStockLocationsActivityResult;
import com.flowzati.archone.orchestration.contract.activity.inventory.CompleteOutboundMovementsActivityInput;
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
import com.flowzati.archone.orchestration.contract.workflow.order.result.OrderFulfillmentOutcome;
import com.flowzati.archone.orchestration.contract.workflow.order.result.OrderFulfillmentPhase;
import com.flowzati.archone.orchestration.contract.workflow.order.result.OrderFulfillmentSnapshot;
import io.temporal.failure.ApplicationFailure;
import io.temporal.workflow.Workflow;
import io.temporal.workflow.WorkflowInit;
import java.time.Instant;
import java.util.UUID;

/**
 * Coordinates coarse-grained fulfillment across Inventory, Ordering, and Outbound.
 *
 * <p>Temporal retries retryable Activity failures; non-retryable failures remain visible as Workflow failures.
 * Cancellation Updates only record intent. The main flow must wait for an in-flight Activity to return successfully
 * before coordinating cancellation; a pending response does not imply that the external transaction has not committed.
 * Internal Pick, Pack, and Stage operations are not mirrored here; a Shipment unreleased before picking starts is,
 * because Inventory must drop the assigned locations. Signals carry facts produced later by people,
 * equipment, or external systems.
 *
 * <p>Each execution supports one stock operation and one Shipment. Split shipments or warehouse reassignment
 * require an explicit fulfillment attempt or multi-Shipment completion policy, rather than overwriting stored state.
 */
public final class OrderFulfillmentWorkflowImpl implements OrderFulfillmentWorkflow {

    private static final String ORDER_CANCELLATION_REJECTED = "ORDER_CANCELLATION_REJECTED";

    private final InventoryAllocationActivities inventoryAllocationActivities = Workflow.newActivityStub(
            InventoryAllocationActivities.class,
            FulfillmentActivityOptions.forTaskQueue(InventoryAllocationActivities.TASK_QUEUE));
    private final InventoryMovementActivities inventoryMovementActivities = Workflow.newActivityStub(
            InventoryMovementActivities.class,
            FulfillmentActivityOptions.forTaskQueue(InventoryMovementActivities.TASK_QUEUE));
    private final OrderActivities orderActivities = Workflow.newActivityStub(
            OrderActivities.class, FulfillmentActivityOptions.forTaskQueue(OrderActivities.TASK_QUEUE));
    private final ShipmentActivities shipmentActivities = Workflow.newActivityStub(
            ShipmentActivities.class, FulfillmentActivityOptions.forTaskQueue(ShipmentActivities.TASK_QUEUE));

    private final OrderFulfillmentInput workflowInput;
    private final WorkflowProgress progress;
    private final StockReservationState reservationState;
    private final ShipmentState shipmentState;
    private final CancellationState cancellationState;

    /**
     * Initializes identity and query state before any Workflow method or Signal handler runs.
     */
    @WorkflowInit
    public OrderFulfillmentWorkflowImpl(OrderFulfillmentInput input) {
        this.workflowInput = input;
        this.reservationState = new StockReservationState();
        this.shipmentState = new ShipmentState();
        this.cancellationState = new CancellationState();
        this.progress = new WorkflowProgress();
    }

    @Override
    public void execute(OrderFulfillmentInput input) {
        String processId = Workflow.getInfo().getWorkflowId();
        reservationState.markRequested();

        // Stage 1 - 訂單配貨
        enterPhase(OrderFulfillmentPhase.ALLOCATION);
        inventoryAllocationActivities.requestAllocation(new RequestAllocationActivityInput(
                processId, workflowInput.orderId(), workflowInput.orderReceivedAt()));

        Workflow.await(() -> reservationState.isReserved() || cancellationState.isRequested());
        if (cancellationState.isRequested()) {
            CancellationRequestInput request = cancellationState.request();
            cancelOrderActivityAndFinish(processId, request, Instant.ofEpochMilli(Workflow.currentTimeMillis()));
            return;
        }

        // Stage 2 - 倉儲備貨
        enterPhase(OrderFulfillmentPhase.WAREHOUSE_EXECUTION);
        runWarehouseUntilHandoverOrCancellation(processId);
        // Wait for a cancellation request that needs action or a Signal confirming carrier handover.
        Workflow.await(() -> cancellationState.isRequested() || shipmentState.hasHandover());

        // Request Outbound cancellation only while handover remains unconfirmed.
        if (cancellationState.isRequested() && !shipmentState.hasHandover()) {
            requestShipmentCancellationActivity(
                    processId, shipmentState.shipmentIdOrNull(), cancellationState.request());
        }

        // Wait for a Signal confirming cancellation or handover.
        Workflow.await(() -> shipmentState.hasCancellation() || shipmentState.hasHandover());

        // Shipment cancellation is confirmed; finalize Order cancellation.
        if (shipmentState.hasCancellation()) {
            cancelOrderActivityAndFinish(processId, cancellationState.request(), shipmentState.terminalAtOrNull());
            return;
        }

        // Stage 3 - 完成出庫
        enterPhase(OrderFulfillmentPhase.INVENTORY_FINALIZATION);
        inventoryMovementActivities.completeOutboundMovements(new CompleteOutboundMovementsActivityInput(
                processId,
                workflowInput.orderId(),
                reservationState.stockOperationId(),
                shipmentState.shipmentIdOrNull(),
                reservationState.latest().moves().stream()
                        .map(ReservedStockMove::moveId)
                        .toList(),
                shipmentState.terminalAtOrNull()));

        // Stage 4 - 完成履約
        enterPhase(OrderFulfillmentPhase.ORDER_COMPLETION);
        orderActivities.recordOrderFulfillment(new RecordOrderFulfillmentActivityInput(
                processId,
                workflowInput.orderId(),
                shipmentState.shipmentIdOrNull(),
                shipmentState.terminalAtOrNull()));

        markFinished(OrderFulfillmentOutcome.FULFILLMENT_COMPLETED);
    }

    /**
     * 建立出貨單，等它放行後指定儲位並產生揀貨工作，再等到交運。指定時貨不夠就停止派工，等重新保留後再走一次。
     * 收到取消要求或交運就返回，由主流程接手。
     */
    private void runWarehouseUntilHandoverOrCancellation(String processId) {
        while (true) {
            StockReservedInput reservation = reservationState.latest();
            ReleaseToWarehouseActivityResult created =
                    shipmentActivities.releaseToWarehouse(new ReleaseToWarehouseActivityInput(processId, reservation));
            shipmentState.recordCreated(created.shipmentId());
            shipmentState.ignoreReleasesBefore(reservation.reservedAt());

            if (!releaseUntilStockRunsOut(processId, reservation)) {
                return;
            }

            Workflow.await(() -> cancellationState.isRequested() || reservationState.isReserved());
            if (cancellationState.isRequested()) {
                return;
            }
        }
    }

    /**
     * 每放行一次就指定儲位並產生揀貨工作；還沒開始揀就被收回時拿掉儲位，等下一次放行。
     *
     * @return {@code true} 表示指定時或每天檢查時貨不夠，要等重新保留；{@code false} 表示已交運或收到取消要求
     */
    private boolean releaseUntilStockRunsOut(String processId, StockReservedInput reservation) {
        while (true) {
            Workflow.await(() -> cancellationState.isRequested()
                    || shipmentState.hasPendingRelease()
                    || !reservationState.isReserved());
            if (cancellationState.isRequested()) {
                return false;
            }
            if (!shipmentState.hasPendingRelease()) {
                holdShipmentForStock(processId, reservation);
                return true;
            }
            ShipmentState.Release release = shipmentState.takePendingRelease();

            AssignStockLocationsActivityResult assignment = inventoryAllocationActivities.assignStockLocations(
                    new AssignStockLocationsActivityInput(processId, reservation.stockOperationId()));
            switch (assignment.status()) {
                case ASSIGNED ->
                    // 這時出貨單可能已被收回：Outbound 依波次判斷，不會為已收回的那一次放行建立揀貨工作。
                    shipmentActivities.createPickingWork(new CreatePickingWorkActivityInput(
                            processId, reservation.stockOperationId(), release.waveId(), assignment.moves()));
                case WAITING_FOR_STOCK -> {
                    reservationState.markLost(reservation.reservedAt());
                    holdShipmentForStock(processId, reservation);
                    return true;
                }
                case CLOSED ->
                    throw WorkflowFailures.invariantViolation(
                            "Stock operation was closed before its Shipment was picked");
            }

            Workflow.await(() -> cancellationState.isRequested()
                    || shipmentState.hasHandover()
                    || shipmentState.isUnreleased(release));
            if (cancellationState.isRequested() || shipmentState.hasHandover()) {
                return false;
            }
            inventoryAllocationActivities.unassignStockLocations(
                    new UnassignStockLocationsActivityInput(processId, reservation.stockOperationId()));
        }
    }

    private void holdShipmentForStock(String processId, StockReservedInput reservation) {
        shipmentActivities.holdShipmentForStock(
                new HoldShipmentForStockActivityInput(processId, reservation.stockOperationId()));
    }

    @Override
    public void stockReservationLost(StockReservationLostInput loss) {
        if (workflowInput.orderId().equals(loss.orderId())) {
            reservationState.markLost(loss.lostAt());
        }
    }

    @Override
    public void stockReserved(StockReservedInput reservation) {
        if (!workflowInput.orderId().equals(reservation.orderId())
                || cancellationState.hasRequest()
                || !reservationState.isRequested()) {
            return;
        }
        reservationState.recordReserved(reservation);
    }

    @Override
    public void shipmentReleased(ShipmentReleasedInput release) {
        if (!workflowInput.orderId().equals(release.orderId())) {
            return;
        }
        shipmentState.recordReleased(release.shipmentId(), release.waveId(), release.releasedAt());
    }

    @Override
    public void shipmentUnreleased(ShipmentUnreleasedInput unrelease) {
        if (!workflowInput.orderId().equals(unrelease.orderId())) {
            return;
        }
        shipmentState.recordUnreleased(unrelease.shipmentId(), unrelease.waveId(), unrelease.unreleasedAt());
    }

    @Override
    public void validateCancellationRequest(CancellationRequestInput request) {
        if (!workflowInput.orderId().equals(request.orderId())) {
            throw new IllegalArgumentException("Cancellation request belongs to another order");
        }
    }

    @Override
    public void shipmentHandedOverToCarrier(ShipmentHandedOverToCarrierInput reportedCarrierHandover) {
        if (!workflowInput.orderId().equals(reportedCarrierHandover.orderId())) {
            return;
        }
        shipmentState.recordHandover(reportedCarrierHandover.shipmentId(), reportedCarrierHandover.handedOverAt());
    }

    @Override
    public void shipmentCancelled(ShipmentCancelledInput reportedCancellation) {
        if (!workflowInput.orderId().equals(reportedCancellation.orderId())
                || !shipmentState.canAcceptTerminalFor(reportedCancellation.shipmentId())) {
            return;
        }
        if (!cancellationState.matchesRequest(reportedCancellation.cancellationRequestId())) {
            throw WorkflowFailures.invariantViolation(
                    "Shipment cancellation belongs to an unknown Workflow cancellation request");
        }
        if (cancellationState.isRejected()) {
            throw WorkflowFailures.invariantViolation("Shipment cancellation conflicts with Outbound rejection");
        }
        shipmentState.recordCancelled(reportedCancellation.shipmentId(), reportedCancellation.cancelledAt());
    }

    /**
     * Accepts or rejects cancellation intent without performing cancellation.
     */
    @Override
    public CancellationRequestResult requestCancellation(CancellationRequestInput request) {
        if (cancellationState.conflictsWith(request)) {
            return new CancellationRequestResult(
                    CancellationRequestStatus.CONFLICT, cancellationState.requestIdOrNull());
        }
        if (cancellationState.isOrderCancelled()) {
            return new CancellationRequestResult(
                    CancellationRequestStatus.ALREADY_CANCELLED, cancellationState.requestIdOrNull());
        }
        if (shipmentState.hasHandover() || cancellationState.isRejected()) {
            UUID effectiveRequestId = cancellationState.effectiveRequestId(request.requestId());
            return new CancellationRequestResult(CancellationRequestStatus.REJECTED, effectiveRequestId);
        }
        if (cancellationState.hasRequest()) {
            return new CancellationRequestResult(
                    CancellationRequestStatus.ALREADY_REQUESTED, cancellationState.requestIdOrNull());
        }

        cancellationState.recordRequest(request);
        return new CancellationRequestResult(CancellationRequestStatus.ACCEPTED, request.requestId());
    }

    @Override
    public OrderFulfillmentSnapshot state() {
        return new OrderFulfillmentSnapshot(
                workflowInput.orderId(),
                progress.phase(),
                reservationState.state(),
                cancellationState.state(),
                cancellationState.requestIdOrNull(),
                cancellationState.requestedAtOrNull(),
                progress.outcome(),
                reservationState.stockOperationId(),
                shipmentState.shipmentIdOrNull(),
                shipmentState.terminalStatusOrNull(),
                shipmentState.terminalAtOrNull(),
                cancellationState.cancelledAt(),
                progress.phaseEnteredAt());
    }

    /**
     * Submits an Outbound cancellation request and handles its acknowledgement; the main flow waits for the terminal Signal.
     * If Outbound rejects the request, return to the warehouse phase without inferring carrier handover.
     */
    private void requestShipmentCancellationActivity(
            String processId, UUID shipmentId, CancellationRequestInput request) {
        enterPhase(OrderFulfillmentPhase.CANCELLING);
        CancelShipmentActivityStatus status =
                shipmentActivities.requestShipmentCancellation(new CancelShipmentActivityInput(
                        processId,
                        request.requestId(),
                        workflowInput.orderId(),
                        shipmentId,
                        request.requestedAt(),
                        request.reason()));
        if (status == CancelShipmentActivityStatus.REJECTED) {
            if (shipmentState.hasCancellation()) {
                throw WorkflowFailures.invariantViolation("Shipment cancellation conflicts with Outbound rejection");
            }
            cancellationState.markRejected();
            enterPhase(OrderFulfillmentPhase.WAREHOUSE_EXECUTION);
        }
    }

    /**
     * Cancels the Order and marks the Workflow finished after Ordering confirms success, including an identical replay.
     * Does not wait for Inventory resource release driven by OrderCancelled. The caller must exit its execution path.
     */
    private void cancelOrderActivityAndFinish(String processId, CancellationRequestInput request, Instant cancelledAt) {
        enterPhase(OrderFulfillmentPhase.CANCELLING);
        CancelOrderActivityResult result = orderActivities.cancelOrder(new CancelOrderActivityInput(
                processId, request.requestId(), workflowInput.orderId(), cancelledAt, request.reason()));
        if (result.status() == CancelOrderActivityStatus.REJECTED) {
            throw ApplicationFailure.newNonRetryableFailure(
                    "Ordering rejected cancellation for Order: " + workflowInput.orderId(),
                    ORDER_CANCELLATION_REJECTED);
        }
        cancellationState.markOrderCancelled(cancelledAt);
        markFinished(OrderFulfillmentOutcome.ORDER_CANCELLED);
    }

    /**
     * Records the final phase and outcome; does not stop execution of the calling method.
     */
    private void markFinished(OrderFulfillmentOutcome outcome) {
        progress.enterPhase(
                OrderFulfillmentPhase.FINISHED, outcome, Instant.ofEpochMilli(Workflow.currentTimeMillis()));
    }

    private void enterPhase(OrderFulfillmentPhase phase) {
        progress.enterPhase(phase, Instant.ofEpochMilli(Workflow.currentTimeMillis()));
    }
}

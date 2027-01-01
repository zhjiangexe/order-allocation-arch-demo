package com.flowzati.archone.fulfillment.infrastructure.temporal;

import static io.temporal.api.enums.v1.WorkflowIdConflictPolicy.WORKFLOW_ID_CONFLICT_POLICY_FAIL;
import static io.temporal.api.enums.v1.WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.fulfillment.application.invocation.RecordShipmentCancelledCommand;
import com.flowzati.archone.fulfillment.application.invocation.RecordShipmentHandedOverCommand;
import com.flowzati.archone.fulfillment.application.invocation.RecordShipmentReleasedCommand;
import com.flowzati.archone.fulfillment.application.invocation.RecordShipmentUnreleasedCommand;
import com.flowzati.archone.fulfillment.application.invocation.RecordStockReservationLostCommand;
import com.flowzati.archone.fulfillment.application.invocation.RecordStockReservedCommand;
import com.flowzati.archone.fulfillment.application.invocation.ReservedStockMoveLine;
import com.flowzati.archone.orchestration.contract.workflow.order.OrderFulfillmentWorkflow;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.ReservedStockMove;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.ShipmentCancelledInput;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.ShipmentHandedOverToCarrierInput;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.ShipmentReleasedInput;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.ShipmentUnreleasedInput;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.StockReservationLostInput;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.StockReservedInput;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TemporalOrderFulfillmentWorkflowAdapterTest {

    private static final UUID ORDER_ID = IdGenerator.nextId();
    private static final Instant AT = Instant.parse("2026-08-19T10:00:00Z");

    private final WorkflowClient workflowClient = mock(WorkflowClient.class);
    private final OrderFulfillmentWorkflow workflow = mock(OrderFulfillmentWorkflow.class);
    private final TemporalOrderFulfillmentWorkflowAdapter adapter =
            new TemporalOrderFulfillmentWorkflowAdapter(workflowClient);

    @Test
    void preventsStartingAnotherFulfillmentWorkflowForTheSameOrder() {
        WorkflowOptions options = TemporalOrderFulfillmentWorkflowAdapter.workflowOptions(ORDER_ID);

        assertThat(options.getWorkflowId()).isEqualTo(OrderFulfillmentWorkflow.workflowId(ORDER_ID));
        assertThat(options.getWorkflowIdConflictPolicy()).isEqualTo(WORKFLOW_ID_CONFLICT_POLICY_FAIL);
        assertThat(options.getWorkflowIdReusePolicy()).isEqualTo(WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE);
        assertThat(options.getTaskQueue()).isEqualTo(OrderFulfillmentWorkflow.TASK_QUEUE);
    }

    @Test
    void signalsStockReservation() {
        givenWorkflow();
        UUID stockOperationId = IdGenerator.nextId();
        UUID ownerId = IdGenerator.nextId();
        UUID facilityId = IdGenerator.nextId();
        UUID orderLineId = IdGenerator.nextId();
        UUID moveId = IdGenerator.nextId();

        adapter.stockReserved(new RecordStockReservedCommand(
                stockOperationId,
                ORDER_ID,
                ownerId,
                facilityId,
                List.of(new ReservedStockMoveLine(orderLineId, moveId, "SKU-1", 3)),
                AT.plusSeconds(3600),
                80,
                AT));

        verify(workflow)
                .stockReserved(new StockReservedInput(
                        stockOperationId,
                        ORDER_ID,
                        ownerId,
                        facilityId,
                        List.of(new ReservedStockMove(orderLineId, moveId, "SKU-1", 3)),
                        AT.plusSeconds(3600),
                        80,
                        AT));
    }

    @Test
    void signalsShipmentRelease() {
        givenWorkflow();
        UUID shipmentId = IdGenerator.nextId();
        UUID waveId = IdGenerator.nextId();

        adapter.shipmentReleased(new RecordShipmentReleasedCommand(ORDER_ID, shipmentId, waveId, AT));

        verify(workflow).shipmentReleased(new ShipmentReleasedInput(ORDER_ID, shipmentId, waveId, AT));
    }

    @Test
    void signalsALostReservation() {
        givenWorkflow();
        UUID stockOperationId = IdGenerator.nextId();

        adapter.stockReservationLost(new RecordStockReservationLostCommand(stockOperationId, ORDER_ID, AT));

        verify(workflow).stockReservationLost(new StockReservationLostInput(stockOperationId, ORDER_ID, AT));
    }

    @Test
    void signalsShipmentUnrelease() {
        givenWorkflow();
        UUID shipmentId = IdGenerator.nextId();
        UUID waveId = IdGenerator.nextId();

        adapter.shipmentUnreleased(new RecordShipmentUnreleasedCommand(ORDER_ID, shipmentId, waveId, AT));

        verify(workflow).shipmentUnreleased(new ShipmentUnreleasedInput(ORDER_ID, shipmentId, waveId, AT));
    }

    @Test
    void signalsShipmentHandover() {
        givenWorkflow();
        UUID shipmentId = IdGenerator.nextId();

        adapter.shipmentHandedOver(new RecordShipmentHandedOverCommand(ORDER_ID, shipmentId, AT));

        verify(workflow).shipmentHandedOverToCarrier(new ShipmentHandedOverToCarrierInput(ORDER_ID, shipmentId, AT));
    }

    @Test
    void signalsShipmentCancellation() {
        givenWorkflow();
        UUID shipmentId = IdGenerator.nextId();
        UUID cancellationRequestId = IdGenerator.nextId();

        adapter.shipmentCancelled(new RecordShipmentCancelledCommand(ORDER_ID, shipmentId, cancellationRequestId, AT));

        verify(workflow).shipmentCancelled(new ShipmentCancelledInput(ORDER_ID, shipmentId, cancellationRequestId, AT));
    }

    private void givenWorkflow() {
        when(workflowClient.newWorkflowStub(
                        OrderFulfillmentWorkflow.class, OrderFulfillmentWorkflow.workflowId(ORDER_ID)))
                .thenReturn(workflow);
    }
}

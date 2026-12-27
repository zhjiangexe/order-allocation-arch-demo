package com.flowzati.archone.inventory.movement.entrypoint.temporal;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.flowzati.archone.inventory.movement.application.invocation.CompleteOutboundMovementsCommand;
import com.flowzati.archone.inventory.movement.application.invocation.ConfirmStockReceiptCommand;
import com.flowzati.archone.inventory.movement.application.usecase.CompleteOutboundMovementsUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.ConfirmStockReceiptUsecase;
import com.flowzati.archone.orchestration.contract.activity.inventory.CompleteOutboundMovementsActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inventory.ConfirmStockReceiptActivityInput;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TemporalInventoryMovementActivitiesAdapterTest {

    private final CompleteOutboundMovementsUsecase completeOutboundMovementsUsecase =
            mock(CompleteOutboundMovementsUsecase.class);
    private final ConfirmStockReceiptUsecase confirmStockReceiptUsecase = mock(ConfirmStockReceiptUsecase.class);
    private final TemporalInventoryMovementActivitiesAdapter activities =
            new TemporalInventoryMovementActivitiesAdapter(
                    completeOutboundMovementsUsecase, confirmStockReceiptUsecase);

    @Test
    void mapsWorkflowInputToMovementCommand() {
        UUID orderId = UUID.randomUUID();
        UUID stockOperationId = UUID.randomUUID();
        UUID shipmentId = UUID.randomUUID();
        UUID movementId = UUID.randomUUID();
        Instant occurredAt = Instant.parse("2026-08-19T10:00:00Z");

        activities.completeOutboundMovements(new CompleteOutboundMovementsActivityInput(
                "process-1", orderId, stockOperationId, shipmentId, List.of(movementId), occurredAt));

        verify(completeOutboundMovementsUsecase)
                .execute(new CompleteOutboundMovementsCommand(
                        orderId, shipmentId, stockOperationId, List.of(movementId), occurredAt));
    }

    @Test
    void mapsPutawayToStockReceiptCommand() {
        UUID receiptId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID facilityId = UUID.randomUUID();
        UUID locationId = UUID.randomUUID();
        UUID inboundOrderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        LocalDate inDate = LocalDate.of(2026, 12, 26);
        LocalDate expiryDate = LocalDate.of(2027, 12, 26);

        activities.confirmStockReceipt(new ConfirmStockReceiptActivityInput(
                receiptId, ownerId, facilityId, locationId, "SKU-1", inDate, expiryDate, 60, inboundOrderId, userId));

        verify(confirmStockReceiptUsecase)
                .execute(new ConfirmStockReceiptCommand(
                        receiptId,
                        ownerId,
                        facilityId,
                        locationId,
                        "SKU-1",
                        inDate,
                        expiryDate,
                        60,
                        inboundOrderId,
                        userId));
    }
}

package com.flowzati.archone.inventory.allocation.entrypoint.messaging;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.flowzati.archone.contracts.outbound.v1.ShipmentReleasedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentUnreleasedIntegrationEvent;
import com.flowzati.archone.inventory.allocation.application.invocation.AssignStockLocationsCommand;
import com.flowzati.archone.inventory.allocation.application.invocation.UnassignStockLocationsCommand;
import com.flowzati.archone.inventory.allocation.application.usecase.AssignStockLocationsUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.UnassignStockLocationsUsecase;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AllocationShipmentReleaseEventConsumerTest {

    private static final Instant NOW = Instant.parse("2026-08-10T02:00:00Z");

    private final AssignStockLocationsUsecase assign = mock(AssignStockLocationsUsecase.class);
    private final UnassignStockLocationsUsecase unassign = mock(UnassignStockLocationsUsecase.class);
    private final AllocationShipmentReleaseEventConsumer consumer =
            new AllocationShipmentReleaseEventConsumer(assign, unassign);
    private final UUID stockOperationId = UUID.randomUUID();
    private final UUID waveId = UUID.randomUUID();

    @Test
    void assignsLocationsForTheReleaseAndCarriesItsIdentity() {
        consumer.onShipmentReleased(new ShipmentReleasedIntegrationEvent(
                UUID.randomUUID(), UUID.randomUUID(), stockOperationId, UUID.randomUUID(), waveId, NOW));

        verify(assign).execute(new AssignStockLocationsCommand(stockOperationId, waveId));
        verifyNoInteractions(unassign);
    }

    @Test
    void acceptsAReleaseSentBeforeWavesWereIdentified() {
        consumer.onShipmentReleased(new ShipmentReleasedIntegrationEvent(
                UUID.randomUUID(), UUID.randomUUID(), stockOperationId, UUID.randomUUID(), null, NOW));

        verify(assign).execute(new AssignStockLocationsCommand(stockOperationId, null));
    }

    @Test
    void unassignsLocationsWhenTheShipmentIsUnreleased() {
        consumer.onShipmentUnreleased(new ShipmentUnreleasedIntegrationEvent(
                UUID.randomUUID(), UUID.randomUUID(), stockOperationId, UUID.randomUUID(), waveId, NOW));

        verify(unassign).execute(new UnassignStockLocationsCommand(stockOperationId));
        verifyNoInteractions(assign);
    }
}

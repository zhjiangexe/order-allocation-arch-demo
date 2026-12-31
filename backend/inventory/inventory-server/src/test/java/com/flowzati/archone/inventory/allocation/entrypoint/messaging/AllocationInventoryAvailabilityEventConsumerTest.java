package com.flowzati.archone.inventory.allocation.entrypoint.messaging;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.flowzati.archone.contracts.inventory.v1.StockAvailabilityIncreasedIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.allocation.application.invocation.ReserveNextStockOperationCommand;
import com.flowzati.archone.inventory.allocation.application.usecase.ReserveNextStockOperationUsecase;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AllocationInventoryAvailabilityEventConsumerTest {

    @Test
    void shouldTranslateAvailabilityEventToOneBoundedWaitingDemandCommand() {
        ReserveNextStockOperationUsecase reserveNextStockOperationUsecase =
                mock(ReserveNextStockOperationUsecase.class);
        AllocationInventoryAvailabilityEventConsumer consumer =
                new AllocationInventoryAvailabilityEventConsumer(reserveNextStockOperationUsecase);
        UUID ownerId = IdGenerator.nextId();
        UUID facilityId = IdGenerator.nextId();
        UUID locationId = IdGenerator.nextId();

        consumer.onStockAvailabilityIncreased(new StockAvailabilityIncreasedIntegrationEvent(
                IdGenerator.nextId(), ownerId, facilityId, locationId, "SKU-1", 5));

        verify(reserveNextStockOperationUsecase)
                .execute(ReserveNextStockOperationCommand.forQueue(ownerId, facilityId, "SKU-1"));
    }
}

package com.flowzati.archone.outbound.process.application.usecase;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.shipment.application.invocation.CompleteShipmentCancellationCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CompleteShipmentCancellationUsecase;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProcessCancellingShipmentsInteractorTest {

    private static final Instant NOW = Instant.parse("2026-08-20T01:00:10Z");

    private final ShipmentStore shipmentStore = mock(ShipmentStore.class);
    private final CompleteShipmentCancellationUsecase completion = mock(CompleteShipmentCancellationUsecase.class);
    private final BusinessClock appClock = mock(BusinessClock.class);

    @Test
    void completesEveryPersistedCancellationCandidate() {
        UUID first = IdGenerator.nextId();
        UUID second = IdGenerator.nextId();
        when(appClock.instant()).thenReturn(NOW);
        when(shipmentStore.findCancelling(25)).thenReturn(List.of(first, second));

        usecase().execute();

        verify(completion).execute(new CompleteShipmentCancellationCommand(first, NOW));
        verify(completion).execute(new CompleteShipmentCancellationCommand(second, NOW));
    }

    @Test
    void isolatesOneFailureWithoutBlockingTheRestOfTheBatch() {
        UUID failed = IdGenerator.nextId();
        UUID following = IdGenerator.nextId();
        when(appClock.instant()).thenReturn(NOW);
        when(shipmentStore.findCancelling(25)).thenReturn(List.of(failed, following));
        doThrow(new IllegalStateException("conflict"))
                .when(completion)
                .execute(new CompleteShipmentCancellationCommand(failed, NOW));

        usecase().execute();

        verify(completion).execute(new CompleteShipmentCancellationCommand(following, NOW));
    }

    private ProcessCancellingShipmentsInteractor usecase() {
        return new ProcessCancellingShipmentsInteractor(shipmentStore, completion, appClock, 25);
    }
}

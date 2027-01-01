package com.flowzati.archone.outbound.process.application.usecase;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.process.application.invocation.SimulatePutbackCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProcessCancellingShipmentsInteractorTest {

    private static final Instant NOW = Instant.parse("2026-08-20T01:00:10Z");

    private final ShipmentStore shipmentStore = mock(ShipmentStore.class);
    private final SimulatePutbackUsecase simulatePutback = mock(SimulatePutbackUsecase.class);
    private final BusinessClock appClock = mock(BusinessClock.class);

    @Test
    void completesEveryPersistedCancellationCandidate() {
        UUID first = IdGenerator.nextId();
        UUID second = IdGenerator.nextId();
        when(appClock.instant()).thenReturn(NOW);
        when(shipmentStore.findCancelling(25)).thenReturn(List.of(first, second));

        usecase().execute();

        verify(simulatePutback).handle(new SimulatePutbackCommand(first, NOW));
        verify(simulatePutback).handle(new SimulatePutbackCommand(second, NOW));
    }

    @Test
    void isolatesOneFailureWithoutBlockingTheRestOfTheBatch() {
        UUID failed = IdGenerator.nextId();
        UUID following = IdGenerator.nextId();
        when(appClock.instant()).thenReturn(NOW);
        when(shipmentStore.findCancelling(25)).thenReturn(List.of(failed, following));
        doThrow(new IllegalStateException("conflict"))
                .when(simulatePutback)
                .handle(new SimulatePutbackCommand(failed, NOW));

        usecase().execute();

        verify(simulatePutback).handle(new SimulatePutbackCommand(following, NOW));
    }

    private ProcessCancellingShipmentsInteractor usecase() {
        return new ProcessCancellingShipmentsInteractor(shipmentStore, simulatePutback, appClock, 25);
    }
}

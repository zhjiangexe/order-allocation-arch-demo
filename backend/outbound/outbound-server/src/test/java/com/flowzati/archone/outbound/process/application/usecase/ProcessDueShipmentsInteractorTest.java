package com.flowzati.archone.outbound.process.application.usecase;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.process.application.invocation.SimulateWaveReleaseCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

class ProcessDueShipmentsInteractorTest {

    private static final Instant NOW = Instant.parse("2026-08-20T01:00:10Z");

    private final ShipmentStore shipmentStore = mock(ShipmentStore.class);
    private final SimulateWaveReleaseUsecase simulator = mock(SimulateWaveReleaseUsecase.class);
    private final BusinessClock appClock = mock(BusinessClock.class);

    @Test
    void scansThePersistedTenSecondWindowAndProcessesEveryDueShipment() {
        UUID first = IdGenerator.nextId();
        UUID second = IdGenerator.nextId();
        when(appClock.instant()).thenReturn(NOW);
        when(shipmentStore.findCreatedAtOrBefore(NOW.minusSeconds(10), 25)).thenReturn(List.of(first, second));

        usecase().execute();

        verify(simulator).handle(new SimulateWaveReleaseCommand(first, NOW));
        verify(simulator).handle(new SimulateWaveReleaseCommand(second, NOW));
    }

    @Test
    void defersAnOptimisticConflictWithoutBlockingTheRestOfTheBatch() {
        UUID conflicted = IdGenerator.nextId();
        UUID following = IdGenerator.nextId();
        when(appClock.instant()).thenReturn(NOW);
        when(shipmentStore.findCreatedAtOrBefore(NOW.minusSeconds(10), 25)).thenReturn(List.of(conflicted, following));
        doThrow(new OptimisticLockingFailureException("conflict"))
                .when(simulator)
                .handle(new SimulateWaveReleaseCommand(conflicted, NOW));

        usecase().execute();

        verify(simulator).handle(new SimulateWaveReleaseCommand(following, NOW));
    }

    private ProcessDueShipmentsInteractor usecase() {
        return new ProcessDueShipmentsInteractor(shipmentStore, simulator, appClock, Duration.ofSeconds(10), 25);
    }
}

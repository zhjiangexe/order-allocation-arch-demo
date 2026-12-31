package com.flowzati.archone.outbound.process.application.usecase;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.process.application.invocation.SimulatePickingToHandoverCommand;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

class ProcessOpenPickingWorksInteractorTest {

    private static final Instant NOW = Instant.parse("2026-08-20T01:00:10Z");

    private final PickingWorkStore pickingWorkStore = mock(PickingWorkStore.class);
    private final SimulatePickingToHandoverUsecase simulator = mock(SimulatePickingToHandoverUsecase.class);
    private final BusinessClock appClock = mock(BusinessClock.class);

    @Test
    void processesEveryShipmentWithOpenPickingWork() {
        UUID first = IdGenerator.nextId();
        UUID second = IdGenerator.nextId();
        when(appClock.instant()).thenReturn(NOW);
        when(pickingWorkStore.findShipmentIdsWithOpenWork(25)).thenReturn(List.of(first, second));

        usecase().execute();

        verify(simulator).handle(new SimulatePickingToHandoverCommand(first, NOW));
        verify(simulator).handle(new SimulatePickingToHandoverCommand(second, NOW));
    }

    @Test
    void defersAnOptimisticConflictWithoutBlockingTheRestOfTheBatch() {
        UUID conflicted = IdGenerator.nextId();
        UUID following = IdGenerator.nextId();
        when(appClock.instant()).thenReturn(NOW);
        when(pickingWorkStore.findShipmentIdsWithOpenWork(25)).thenReturn(List.of(conflicted, following));
        doThrow(new OptimisticLockingFailureException("conflict"))
                .when(simulator)
                .handle(new SimulatePickingToHandoverCommand(conflicted, NOW));

        usecase().execute();

        verify(simulator).handle(new SimulatePickingToHandoverCommand(following, NOW));
    }

    private ProcessOpenPickingWorksInteractor usecase() {
        return new ProcessOpenPickingWorksInteractor(pickingWorkStore, simulator, appClock, 25);
    }
}

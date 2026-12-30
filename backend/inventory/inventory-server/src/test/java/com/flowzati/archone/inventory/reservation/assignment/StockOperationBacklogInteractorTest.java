package com.flowzati.archone.inventory.reservation.assignment.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.allocation.application.invocation.ReserveNextStockOperationCommand;
import com.flowzati.archone.inventory.allocation.application.state.ReservationQueueKey;
import com.flowzati.archone.inventory.allocation.application.store.StockReservationBacklogStore;
import com.flowzati.archone.inventory.allocation.application.usecase.ReserveNextStockOperationUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.StockOperationBacklogInteractor;
import com.flowzati.archone.inventory.testsupport.InventoryFixtures;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Pending operation backlog assignment")
class StockOperationBacklogInteractorTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 8, 27);
    private static final UUID OWNER_ID = uuid(1);
    private static final UUID FACILITY_ID = uuid(2);
    private final StockReservationBacklogStore backlog = mock(StockReservationBacklogStore.class);
    private final ReserveNextStockOperationUsecase reserveNextStockOperationUsecase =
            mock(ReserveNextStockOperationUsecase.class);
    private final StockOperationBacklogInteractor usecase =
            new StockOperationBacklogInteractor(backlog, reserveNextStockOperationUsecase, appClock());

    @Test
    void drainsSuccessfulQueuesInFairRounds() {
        var first = queueKey("SKU-1");
        var second = queueKey("SKU-2");
        when(backlog.findQueueKeysWithAvailableStock(TODAY, 200, null)).thenReturn(List.of(first, second));
        when(reserveNextStockOperationUsecase.execute(command(first))).thenReturn(true, false);
        when(reserveNextStockOperationUsecase.execute(command(second))).thenReturn(true, true, false);
        usecase.execute();
        var order = inOrder(reserveNextStockOperationUsecase);
        order.verify(reserveNextStockOperationUsecase).execute(command(first));
        order.verify(reserveNextStockOperationUsecase).execute(command(second));
        order.verify(reserveNextStockOperationUsecase).execute(command(first));
        order.verify(reserveNextStockOperationUsecase, times(2)).execute(command(second));
        verify(backlog).findQueueKeysWithAvailableStock(TODAY, 200, second);
        verifyNoMoreInteractions(reserveNextStockOperationUsecase);
    }

    @Test
    void scansPastTwoHundredShortageQueuesWithinOneRunAndStartsFreshNextRun() {
        var shortages = java.util.stream.IntStream.range(0, 200)
                .mapToObj(i -> queueKey(String.format("SKU-%03d", i)))
                .toList();
        var ready = queueKey("SKU-200");
        when(backlog.findQueueKeysWithAvailableStock(TODAY, 200, null)).thenReturn(shortages);
        when(backlog.findQueueKeysWithAvailableStock(TODAY, 200, shortages.getLast()))
                .thenReturn(List.of(ready));
        when(reserveNextStockOperationUsecase.execute(command(ready))).thenReturn(true, false);
        usecase.execute();
        verify(reserveNextStockOperationUsecase, times(2)).execute(command(ready));
        for (var queue : shortages) {
            verify(reserveNextStockOperationUsecase).execute(command(queue));
        }
        usecase.execute();
        verify(backlog, times(2)).findQueueKeysWithAvailableStock(TODAY, 200, null);
        verify(reserveNextStockOperationUsecase, times(3)).execute(command(ready));
    }

    @Test
    void isolatesQueueFailureAndContinuesToNextPage() {
        var failed = queueKey("SKU-1");
        var following = queueKey("SKU-2");
        when(backlog.findQueueKeysWithAvailableStock(TODAY, 200, null)).thenReturn(List.of(failed));
        when(backlog.findQueueKeysWithAvailableStock(TODAY, 200, failed)).thenReturn(List.of(following));
        when(reserveNextStockOperationUsecase.execute(command(failed)))
                .thenThrow(new IllegalStateException("unexpected"));
        usecase.execute();
        var order = inOrder(reserveNextStockOperationUsecase);
        order.verify(reserveNextStockOperationUsecase).execute(command(failed));
        order.verify(reserveNextStockOperationUsecase).execute(command(following));
        verifyNoMoreInteractions(reserveNextStockOperationUsecase);
    }

    @Test
    void propagatesQueueDiscoveryFailure() {
        var failure = new IllegalStateException("scan failed");
        when(backlog.findQueueKeysWithAvailableStock(TODAY, 200, null)).thenThrow(failure);
        assertThatThrownBy(usecase::execute).isSameAs(failure);
        verifyNoMoreInteractions(reserveNextStockOperationUsecase);
    }

    private static ReservationQueueKey queueKey(String skuCode) {
        return new ReservationQueueKey(OWNER_ID, FACILITY_ID, skuCode);
    }

    private static ReserveNextStockOperationCommand command(ReservationQueueKey queueKey) {
        return new ReserveNextStockOperationCommand(queueKey);
    }

    private static BusinessClock appClock() {
        return InventoryFixtures.businessClock(
                Clock.fixed(Instant.parse("2026-08-26T16:00:00Z"), ZoneId.of("UTC")), "Asia/Taipei");
    }

    private static UUID uuid(int seed) {
        return UUID.fromString(String.format("00000000-0000-7000-8000-%012d", seed));
    }
}

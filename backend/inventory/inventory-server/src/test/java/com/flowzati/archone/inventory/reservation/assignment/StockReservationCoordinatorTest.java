package com.flowzati.archone.inventory.reservation.assignment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.inventory.allocation.application.service.StockReservationCoordinator;
import com.flowzati.archone.inventory.allocation.application.service.StockReservationService;
import com.flowzati.archone.inventory.allocation.application.state.ReservationQueueKey;
import com.flowzati.archone.inventory.allocation.application.state.StockOperationPredecessor;
import com.flowzati.archone.inventory.allocation.application.store.OwnerAllocationPolicyStore;
import com.flowzati.archone.inventory.allocation.application.store.StockReservationCandidateStore;
import com.flowzati.archone.inventory.allocation.domain.enums.AllocationSequencePolicy;
import com.flowzati.archone.inventory.allocation.domain.valueobject.SkuQuantities;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockOperationDemand;
import com.flowzati.archone.inventory.allocation.planning.testsupport.StockOperationDemandFactory;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperation;
import com.flowzati.archone.inventory.movement.domain.enums.MoveState;
import com.flowzati.archone.inventory.movement.domain.enums.MovementAssignmentPolicy;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationDirection;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import com.flowzati.archone.inventory.testsupport.InventoryFixtures;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

@DisplayName("整張單保留數量的共用流程")
class StockReservationCoordinatorTest {

    private static final UUID STOCK_OPERATION_ID = uuid(1);
    private static final UUID OWNER_ID = uuid(2);
    private static final UUID LOCATION_ID = uuid(3);
    private static final UUID FACILITY_ID = uuid(70);
    private static final UUID DESTINATION_ID = uuid(4);
    private static final UUID MOVE_ID = uuid(5);
    private static final Instant NOW = Instant.parse("2026-08-27T01:00:00Z");
    private static final LocalDate TODAY = LocalDate.ofInstant(NOW, ZoneOffset.UTC);

    private StockReservationCandidateStore reservationCandidateStore;
    private StockReservationService stockReservationService;
    private StockReservationCoordinator coordinator;
    private final OwnerAllocationPolicyStore ownerAllocationPolicyStore = mock(OwnerAllocationPolicyStore.class);
    private StockOperationDemand demand;

    @BeforeEach
    void setUp() {
        reservationCandidateStore = mock(StockReservationCandidateStore.class);
        stockReservationService = mock(StockReservationService.class);
        coordinator = new StockReservationCoordinator(
                reservationCandidateStore,
                ownerAllocationPolicyStore,
                stockReservationService,
                InventoryFixtures.businessClock(Clock.fixed(NOW, ZoneOffset.UTC), "UTC"));
        when(ownerAllocationPolicyStore.find(OWNER_ID)).thenReturn(AllocationSequencePolicy.FIFO);
        demand = demand();
        when(stockReservationService.reserve(demand, Map.of())).thenReturn(SkuQuantities.empty());
    }

    @Test
    @DisplayName("沒有更早的單在等同一商品時，才保留數量")
    void reservesAfterCheckingPredecessors() {
        when(reservationCandidateStore.findDemand(STOCK_OPERATION_ID, TODAY)).thenReturn(Optional.of(demand));

        assertThat(coordinator.tryReserve(STOCK_OPERATION_ID)).isTrue();

        InOrder order = inOrder(reservationCandidateStore, ownerAllocationPolicyStore, stockReservationService);
        order.verify(reservationCandidateStore).findDemand(STOCK_OPERATION_ID, TODAY);
        order.verify(ownerAllocationPolicyStore).find(OWNER_ID);
        order.verify(reservationCandidateStore).findPredecessor(demand, AllocationSequencePolicy.FIFO, TODAY);
        order.verify(stockReservationService).reserve(demand, Map.of());
    }

    @Test
    @DisplayName("補貨喚醒走同一套流程")
    void reservesQueueHead() {
        ReservationQueueKey queueKey = new ReservationQueueKey(OWNER_ID, FACILITY_ID, "SKU-A");
        when(reservationCandidateStore.findNext(queueKey, AllocationSequencePolicy.FIFO, TODAY))
                .thenReturn(Optional.of(demand));

        assertThat(coordinator.tryReserveNext(queueKey)).isTrue();

        verify(stockReservationService).reserve(demand, Map.of());
    }

    @Test
    @DisplayName("更早的單也在等同一商品時，不插隊")
    void stopsAtPredecessorWithoutReserving() {
        var predecessor = new StockOperationPredecessor(uuid(99), NOW.minusSeconds(1), Set.of("SKU-A"));
        when(reservationCandidateStore.findDemand(STOCK_OPERATION_ID, TODAY)).thenReturn(Optional.of(demand));
        when(reservationCandidateStore.findPredecessor(demand, AllocationSequencePolicy.FIFO, TODAY))
                .thenReturn(Optional.of(predecessor));

        assertThat(coordinator.tryReserve(STOCK_OPERATION_ID)).isFalse();

        verifyNoInteractions(stockReservationService);
    }

    @Test
    void stopsQueueHeadAtPredecessorWithoutReserving() {
        var queue = new ReservationQueueKey(OWNER_ID, FACILITY_ID, "SKU-A");
        var predecessor = new StockOperationPredecessor(uuid(99), NOW.minusSeconds(1), Set.of("SKU-B"));
        when(reservationCandidateStore.findNext(queue, AllocationSequencePolicy.FIFO, TODAY))
                .thenReturn(Optional.of(demand));
        when(reservationCandidateStore.findPredecessor(demand, AllocationSequencePolicy.FIFO, TODAY))
                .thenReturn(Optional.of(predecessor));

        assertThat(coordinator.tryReserveNext(queue)).isFalse();

        verifyNoInteractions(stockReservationService);
    }

    @Test
    void emptyQueueSkipsPredecessorAndReservation() {
        var queue = new ReservationQueueKey(OWNER_ID, FACILITY_ID, "SKU-A");

        assertThat(coordinator.tryReserveNext(queue)).isFalse();

        verify(reservationCandidateStore, never())
                .findPredecessor(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());
        verifyNoInteractions(stockReservationService);
    }

    @Test
    @DisplayName("隊首等的是比較新鮮的貨時，它不收的貨讓後面的單試試看")
    void letsALaterOrderTakeStockTheHeadDoesNotAccept() {
        var queue = new ReservationQueueKey(OWNER_ID, FACILITY_ID, "SKU-A");
        StockOperationDemand later = mock(StockOperationDemand.class);
        Map<String, LocalDate> limits = Map.of("SKU-A", TODAY);
        when(reservationCandidateStore.findNext(queue, AllocationSequencePolicy.FIFO, TODAY))
                .thenReturn(Optional.of(demand));
        when(stockReservationService.reserve(demand, Map.of())).thenReturn(SkuQuantities.of(Map.of("SKU-A", 1)));
        when(reservationCandidateStore.findNextAcceptingOlderThan(queue, AllocationSequencePolicy.FIFO, TODAY, TODAY))
                .thenReturn(Optional.of(later));
        when(reservationCandidateStore.findExpiryLimits(later, AllocationSequencePolicy.FIFO, TODAY))
                .thenReturn(limits);
        when(stockReservationService.reserve(later, limits)).thenReturn(SkuQuantities.empty());

        assertThat(coordinator.tryReserveNext(queue)).isTrue();
    }

    @Test
    @DisplayName("庫存不足時回報沒有保留")
    void reportsShortage() {
        when(reservationCandidateStore.findDemand(STOCK_OPERATION_ID, TODAY)).thenReturn(Optional.of(demand));
        when(stockReservationService.reserve(demand, Map.of())).thenReturn(SkuQuantities.of(Map.of("SKU-A", 1)));

        assertThat(coordinator.tryReserve(STOCK_OPERATION_ID)).isFalse();
    }

    @Test
    void skipsMissingDemandWithoutFurtherLookups() {
        when(reservationCandidateStore.findDemand(STOCK_OPERATION_ID, TODAY)).thenReturn(Optional.empty());

        assertThat(coordinator.tryReserve(STOCK_OPERATION_ID)).isFalse();

        verify(reservationCandidateStore).findDemand(STOCK_OPERATION_ID, TODAY);
        org.mockito.Mockito.verifyNoMoreInteractions(reservationCandidateStore);
        verifyNoInteractions(ownerAllocationPolicyStore, stockReservationService);
    }

    @Test
    void queueHeadThatDisappearedBeforeProjectionIsNotAnError() {
        assertThat(coordinator.tryReserveNext(new ReservationQueueKey(OWNER_ID, FACILITY_ID, "SKU-A")))
                .isFalse();
        verifyNoInteractions(stockReservationService);
    }

    private static StockOperationDemand demand() {
        StockOperation operation = new StockOperation(
                STOCK_OPERATION_ID,
                uuid(10),
                StockOperationDirection.OUTBOUND,
                OWNER_ID,
                LOCATION_ID,
                DESTINATION_ID,
                StockOperationSource.primaryOrder("ORDER-1"),
                MovementAssignmentPolicy.SHIP_COMPLETE,
                NOW,
                NOW.plusSeconds(3600),
                50,
                StockOperationState.CONFIRMED,
                0L);
        StockMove move = new StockMove(
                MOVE_ID,
                STOCK_OPERATION_ID,
                null,
                OWNER_ID,
                "SKU-A",
                LOCATION_ID,
                DESTINATION_ID,
                "LINE-1",
                1,
                2,
                null,
                MoveState.CONFIRMED,
                NOW,
                null,
                0L);
        return StockOperationDemandFactory.from(FACILITY_ID, operation, List.of(move));
    }

    private static UUID uuid(long value) {
        return new UUID(0, value);
    }
}

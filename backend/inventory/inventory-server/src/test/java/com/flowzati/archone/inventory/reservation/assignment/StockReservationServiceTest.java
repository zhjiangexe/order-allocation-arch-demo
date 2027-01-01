package com.flowzati.archone.inventory.reservation.assignment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.inventory.allocation.application.event.StockReserved;
import com.flowzati.archone.inventory.allocation.application.port.StockReservedPublisher;
import com.flowzati.archone.inventory.allocation.application.service.StockReservationService;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockOperationDemand;
import com.flowzati.archone.inventory.allocation.planning.testsupport.StockOperationDemandFactory;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationStore;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperation;
import com.flowzati.archone.inventory.movement.domain.enums.MoveState;
import com.flowzati.archone.inventory.movement.domain.enums.MovementAssignmentPolicy;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationDirection;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
import com.flowzati.archone.inventory.movement.domain.valueobject.CommittableStock;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import com.flowzati.archone.inventory.testsupport.InventoryFixtures;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@DisplayName("保留整張單的數量")
class StockReservationServiceTest {

    private static final UUID OPERATION_ID = new UUID(0, 1);
    private static final UUID OWNER_ID = new UUID(0, 2);
    private static final UUID FACILITY_ID = new UUID(0, 3);
    private static final Instant NOW = Instant.parse("2026-08-27T01:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-08-27");

    private StockOperationStore stockOperationStore;
    private StockMoveStore stockMoveStore;
    private CommittableStockStore committableStockStore;
    private StockReservedPublisher publisher;
    private StockOperationRecordStore records;
    private StockReservationService service;
    private StockOperation operation;
    private List<StockMove> moves;
    private StockOperationDemand demand;

    @BeforeEach
    void setUp() {
        stockOperationStore = mock(StockOperationStore.class);
        stockMoveStore = mock(StockMoveStore.class);
        committableStockStore = mock(CommittableStockStore.class);
        publisher = mock(StockReservedPublisher.class);
        records = mock(StockOperationRecordStore.class);
        service = new StockReservationService(
                stockOperationStore,
                stockMoveStore,
                committableStockStore,
                records,
                publisher,
                InventoryFixtures.businessClock(Clock.fixed(NOW, ZoneId.of("UTC")), "UTC"));
        operation = operation(StockOperationState.CONFIRMED);
        moves = List.of(move(11, "SKU-A", 6), move(12, "SKU-A", 4), move(13, "SKU-B", 1));
        demand = StockOperationDemandFactory.from(FACILITY_ID, operation, moves);
        when(stockOperationStore.lockById(OPERATION_ID)).thenReturn(Optional.of(operation));
        when(stockMoveStore.lockByStockOperationIdInIdOrder(OPERATION_ID)).thenReturn(moves);
    }

    @Test
    @DisplayName("同商品的多行合計後剛好等於可答應的數量時保留，並通知要出的內容")
    void reservesWhenEverySkuIsCovered() {
        committable(Map.of("SKU-A", 10, "SKU-B", 1));

        assertThat(service.reserve(demand, Map.of()).isEmpty()).isTrue();

        assertThat(operation.state()).isEqualTo(StockOperationState.RESERVED);
        assertThat(moves).allMatch(move -> move.getState() == MoveState.RESERVED);
        verify(records).save(StockOperationRecord.of(OPERATION_ID, StockOperationRecordType.RESERVED));
        ArgumentCaptor<StockReserved> published = ArgumentCaptor.forClass(StockReserved.class);
        verify(publisher).publish(published.capture());
        assertThat(published.getValue().reservedAt()).isEqualTo(NOW);
        assertThat(published.getValue().facilityId()).isEqualTo(FACILITY_ID);
        assertThat(published.getValue().moves())
                .extracting(StockReserved.Move::skuCode, StockReserved.Move::quantity)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("SKU-A", 6),
                        org.assertj.core.groups.Tuple.tuple("SKU-A", 4),
                        org.assertj.core.groups.Tuple.tuple("SKU-B", 1));
        var locks = inOrder(stockOperationStore, stockMoveStore, committableStockStore);
        locks.verify(stockOperationStore).lockById(OPERATION_ID);
        locks.verify(stockMoveStore).lockByStockOperationIdInIdOrder(OPERATION_ID);
        locks.verify(committableStockStore).lockAndFind(OWNER_ID, FACILITY_ID, Set.of("SKU-A", "SKU-B"), TODAY);
    }

    @Test
    @DisplayName("任何一個商品不夠就整張不保留")
    void reservesNothingWhenOneSkuIsShort() {
        committable(Map.of("SKU-A", 10, "SKU-B", 0));

        assertThat(service.reserve(demand, Map.of()).asMap()).containsExactlyEntriesOf(Map.of("SKU-B", 1));

        assertThat(operation.state()).isEqualTo(StockOperationState.CONFIRMED);
        verify(stockMoveStore, never()).saveAll(any());
        verifyNoInteractions(publisher, records);
    }

    @Test
    @DisplayName("保留後才過期讓可答應數量變成負數時，視為沒有貨")
    void treatsNegativeCommittableQuantityAsNone() {
        committable(Map.of("SKU-A", -3, "SKU-B", 1));

        assertThat(service.reserve(demand, Map.of()).asMap()).containsExactlyEntriesOf(Map.of("SKU-A", 10));
    }

    @Test
    @DisplayName("重送時不會再保留一次或再通知一次")
    void ignoresAnOperationThatIsNoLongerWaiting() {
        when(stockOperationStore.lockById(OPERATION_ID))
                .thenReturn(Optional.of(operation(StockOperationState.RESERVED)));

        assertThat(service.reserve(demand, Map.of()).isEmpty()).isTrue();

        verifyNoInteractions(committableStockStore, publisher, records);
    }

    @Test
    @DisplayName("前面的單在等比較新鮮的貨時，只能拿它不收的")
    void usesOnlyStockThePredecessorDoesNotAccept() {
        when(committableStockStore.lockAndFind(OWNER_ID, FACILITY_ID, Set.of("SKU-A", "SKU-B"), TODAY))
                .thenReturn(Map.of(
                        "SKU-A",
                        CommittableStock.none(TODAY)
                                .withUnassigned(TODAY.plusDays(5), 8)
                                .withUnassigned(TODAY.plusDays(90), 100),
                        "SKU-B",
                        CommittableStock.none(TODAY).withUnassigned(null, 1)));

        assertThat(service.reserve(demand, Map.of("SKU-A", TODAY.plusDays(60))).asMap())
                .containsExactlyEntriesOf(Map.of("SKU-A", 2));
    }

    private void committable(Map<String, Integer> quantities) {
        Map<String, CommittableStock> stocks = new java.util.HashMap<>();
        quantities.forEach((skuCode, quantity) -> stocks.put(
                skuCode,
                quantity < 0
                        ? CommittableStock.none(TODAY).withPromised(TODAY, -quantity)
                        : CommittableStock.none(TODAY).withUnassigned(null, quantity)));
        when(committableStockStore.lockAndFind(OWNER_ID, FACILITY_ID, Set.of("SKU-A", "SKU-B"), TODAY))
                .thenReturn(stocks);
    }

    private static StockOperation operation(StockOperationState state) {
        return new StockOperation(
                OPERATION_ID,
                new UUID(0, 4),
                StockOperationDirection.OUTBOUND,
                OWNER_ID,
                new UUID(0, 5),
                new UUID(0, 6),
                StockOperationSource.primaryOrder("ORDER-1"),
                MovementAssignmentPolicy.SHIP_COMPLETE,
                NOW,
                NOW.plusSeconds(3600),
                50,
                state,
                0L);
    }

    private static StockMove move(int id, String skuCode, int quantity) {
        return new StockMove(
                new UUID(0, id),
                OPERATION_ID,
                null,
                OWNER_ID,
                skuCode,
                new UUID(0, 5),
                new UUID(0, 6),
                "LINE-" + id,
                id,
                quantity,
                null,
                MoveState.CONFIRMED,
                NOW,
                null,
                0L);
    }
}

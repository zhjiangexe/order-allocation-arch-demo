package com.flowzati.archone.inventory.movement.cancellation.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.movement.application.enums.StockOperationCancellationStatus;
import com.flowzati.archone.inventory.movement.application.enums.StockOperationLifecycleAction;
import com.flowzati.archone.inventory.movement.application.event.StockOperationLifecycleChanged;
import com.flowzati.archone.inventory.movement.application.invocation.CancelStockOperationCommand.PickedGoods;
import com.flowzati.archone.inventory.movement.application.port.StockOperationLifecycleChangedPublisher;
import com.flowzati.archone.inventory.movement.application.service.StockOperationCancellationService;
import com.flowzati.archone.inventory.movement.application.store.PickShortageStore;
import com.flowzati.archone.inventory.movement.application.store.PutbackHoldStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveLineStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationStore;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperation;
import com.flowzati.archone.inventory.movement.domain.entity.StockMoveLine;
import com.flowzati.archone.inventory.movement.domain.enums.MoveState;
import com.flowzati.archone.inventory.movement.domain.enums.MovementAssignmentPolicy;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationDirection;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
import com.flowzati.archone.inventory.movement.domain.valueobject.PutbackHold;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class StockOperationCancellationServiceTest {

    private static final UUID STOCK_OPERATION_ID = new UUID(0, 1);
    private static final UUID MOVE_ID = new UUID(0, 2);
    private static final UUID EARLIER_QUANT_ID = new UUID(0, 3);
    private static final UUID LATER_QUANT_ID = new UUID(0, 4);
    private static final UUID PICK_TASK_ID = new UUID(0, 11);
    private static final UUID LOCATION_ID = new UUID(0, 8);
    private static final LocalDate EARLIER = LocalDate.parse("2026-08-01");
    private static final LocalDate LATER = LocalDate.parse("2026-08-02");
    private static final Instant NOW = Instant.parse("2026-08-27T09:00:00Z");

    private final StockOperationStore stockOperationStore = mock(StockOperationStore.class);
    private final StockMoveStore stockMoveStore = mock(StockMoveStore.class);
    private final StockMoveLineStore stockMoveLineStore = mock(StockMoveLineStore.class);
    private final StockQuantStore stockQuantStore = mock(StockQuantStore.class);
    private final PutbackHoldStore putbackHoldStore = mock(PutbackHoldStore.class);
    private final PickShortageStore pickShortageStore = mock(PickShortageStore.class);
    private final StockOperationRecordStore records = mock(StockOperationRecordStore.class);
    private final StockOperationLifecycleChangedPublisher lifecyclePublisher =
            mock(StockOperationLifecycleChangedPublisher.class);
    private final StockOperationCancellationService service = new StockOperationCancellationService(
            stockOperationStore,
            stockMoveStore,
            stockMoveLineStore,
            stockQuantStore,
            putbackHoldStore,
            pickShortageStore,
            records,
            lifecyclePublisher);

    @Test
    void cancelsAnOperationThatIsStillWaitingForStock() {
        StockOperation operation = operation(StockOperationState.CONFIRMED);
        StockMove move = move(MoveState.CONFIRMED);
        givenOperation(operation, move, List.of());

        assertThat(service.cancelIfUnassigned(STOCK_OPERATION_ID, NOW))
                .isEqualTo(StockOperationCancellationStatus.CANCELLED);

        assertThat(operation.state()).isEqualTo(StockOperationState.CANCELLED);
        assertThat(move.getState()).isEqualTo(MoveState.CANCELLED);
        // 還在等貨的單沒有占用庫存，取消時沒有東西可以放掉。
        verifyNoInteractions(records, putbackHoldStore);
        assertThat(publishedCancellation().snapshot().moves().getFirst().moveLines())
                .isEmpty();
    }

    @Test
    void recordsThatTheStockOfAReservedOperationWasUnreserved() {
        StockOperation operation = operation(StockOperationState.RESERVED);
        givenOperation(operation, move(MoveState.RESERVED), List.of());

        service.cancelIfUnassigned(STOCK_OPERATION_ID, NOW);

        assertThat(operation.state()).isEqualTo(StockOperationState.CANCELLED);
        verify(records).save(StockOperationRecord.of(STOCK_OPERATION_ID, StockOperationRecordType.UNRESERVED));
    }

    @Test
    void waitsForTheWarehouseOnceLocationsAreAssigned() {
        StockOperation operation = operation(StockOperationState.ASSIGNED);
        givenOperation(operation, move(MoveState.ASSIGNED), List.of(line(5, EARLIER_QUANT_ID, 3)));

        assertThat(service.cancelIfUnassigned(STOCK_OPERATION_ID, NOW))
                .isEqualTo(StockOperationCancellationStatus.AWAITING_WAREHOUSE);

        assertThat(operation.state()).isEqualTo(StockOperationState.ASSIGNED);
        verifyNoInteractions(records, putbackHoldStore, stockQuantStore, lifecyclePublisher);
    }

    @Test
    void releasesEverythingWhenNothingWasPicked() {
        StockOperation operation = operation(StockOperationState.ASSIGNED);
        StockQuant quant = quant(EARLIER_QUANT_ID, EARLIER, 10, 3);
        givenOperation(operation, move(MoveState.ASSIGNED), List.of(line(5, EARLIER_QUANT_ID, 3)), quant);

        assertThat(service.cancel(STOCK_OPERATION_ID, List.of(), NOW))
                .isEqualTo(StockOperationCancellationStatus.CANCELLED);

        assertThat(operation.state()).isEqualTo(StockOperationState.CANCELLED);
        assertThat(quant.getReservedQuantity()).isZero();
        verify(stockMoveLineStore).deleteByMoveIds(List.of(MOVE_ID));
        verify(records).save(StockOperationRecord.of(STOCK_OPERATION_ID, StockOperationRecordType.UNRESERVED));
        verifyNoInteractions(putbackHoldStore);
        assertThat(publishedCancellation()
                        .snapshot()
                        .moves()
                        .getFirst()
                        .moveLines()
                        .getFirst()
                        .stockQuantId())
                .isEqualTo(EARLIER_QUANT_ID);
    }

    @Test
    void keepsPickedGoodsHeldFromTheEarliestReceiptAndReleasesTheRest() {
        StockQuant earlier = quant(EARLIER_QUANT_ID, EARLIER, 1, 1);
        StockQuant later = quant(LATER_QUANT_ID, LATER, 5, 2);
        givenOperation(
                operation(StockOperationState.ASSIGNED),
                move(MoveState.ASSIGNED),
                List.of(line(5, EARLIER_QUANT_ID, 1), line(6, LATER_QUANT_ID, 2)),
                earlier,
                later);

        service.cancel(STOCK_OPERATION_ID, List.of(picked(2)), NOW);

        assertThat(earlier.getReservedQuantity()).isEqualTo(1);
        assertThat(later.getReservedQuantity()).isEqualTo(1);
        verify(putbackHoldStore)
                .saveAll(List.of(
                        PutbackHold.of(PICK_TASK_ID, EARLIER_QUANT_ID, STOCK_OPERATION_ID, 1),
                        PutbackHold.of(PICK_TASK_ID, LATER_QUANT_ID, STOCK_OPERATION_ID, 1)));
        ArgumentCaptor<StockOperationRecord> saved = ArgumentCaptor.forClass(StockOperationRecord.class);
        verify(records, times(2)).save(saved.capture());
        assertThat(saved.getAllValues())
                .extracting(StockOperationRecord::type)
                .containsExactly(StockOperationRecordType.UNRESERVED, StockOperationRecordType.HELD_FOR_PUTBACK);
    }

    @Test
    void rejectsPickedGoodsThatWereNeverAssigned() {
        givenOperation(
                operation(StockOperationState.ASSIGNED),
                move(MoveState.ASSIGNED),
                List.of(line(5, EARLIER_QUANT_ID, 3)),
                quant(EARLIER_QUANT_ID, EARLIER, 10, 3));

        assertThatThrownBy(() -> service.cancel(STOCK_OPERATION_ID, List.of(picked(4)), NOW))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(putbackHoldStore, lifecyclePublisher);
    }

    @Test
    void ignoresARedeliveryAndRefusesACompletedOperation() {
        givenOperation(operation(StockOperationState.CANCELLED), move(MoveState.CANCELLED), List.of());
        assertThat(service.cancel(STOCK_OPERATION_ID, List.of(picked(2)), NOW))
                .isEqualTo(StockOperationCancellationStatus.CANCELLED);

        givenOperation(
                operation(StockOperationState.DONE), move(MoveState.DONE), List.of(line(5, EARLIER_QUANT_ID, 3)));
        assertThat(service.cancel(STOCK_OPERATION_ID, List.of(), NOW))
                .isEqualTo(StockOperationCancellationStatus.NOT_CANCELLABLE);

        verifyNoInteractions(records, putbackHoldStore, stockQuantStore, lifecyclePublisher);
    }

    private StockOperationLifecycleChanged publishedCancellation() {
        ArgumentCaptor<StockOperationLifecycleChanged> event =
                ArgumentCaptor.forClass(StockOperationLifecycleChanged.class);
        verify(lifecyclePublisher).publish(event.capture());
        assertThat(event.getValue().action()).isEqualTo(StockOperationLifecycleAction.CANCELLED);
        return event.getValue();
    }

    private void givenOperation(
            StockOperation operation, StockMove move, List<StockMoveLine> lines, StockQuant... stockQuants) {
        when(stockOperationStore.lockById(STOCK_OPERATION_ID)).thenReturn(Optional.of(operation));
        when(stockMoveStore.lockByStockOperationIdInIdOrder(STOCK_OPERATION_ID)).thenReturn(List.of(move));
        when(stockMoveLineStore.findByMoveIds(List.of(MOVE_ID))).thenReturn(lines);
        when(stockQuantStore.lockByIds(anyCollection())).thenReturn(List.of(stockQuants));
    }

    private static PickedGoods picked(int quantity) {
        return new PickedGoods(PICK_TASK_ID, MOVE_ID, LOCATION_ID, null, quantity);
    }

    private static StockMoveLine line(int id, UUID stockQuantId, int quantity) {
        return new StockMoveLine(new UUID(0, id), MOVE_ID, stockQuantId, quantity);
    }

    private static StockQuant quant(UUID id, LocalDate inDate, int onHand, int reserved) {
        return new StockQuant(id, new UUID(0, 7), LOCATION_ID, "SKU-A", inDate, null, onHand, reserved, 0L);
    }

    private static StockOperation operation(StockOperationState state) {
        return new StockOperation(
                STOCK_OPERATION_ID,
                new UUID(0, 6),
                StockOperationDirection.OUTBOUND,
                new UUID(0, 7),
                new UUID(0, 8),
                new UUID(0, 9),
                StockOperationSource.primaryOrder(new UUID(0, 10).toString()),
                MovementAssignmentPolicy.SHIP_COMPLETE,
                NOW.minusSeconds(60),
                NOW.plusSeconds(3600),
                50,
                state,
                0L);
    }

    private static StockMove move(MoveState state) {
        return new StockMove(
                MOVE_ID,
                STOCK_OPERATION_ID,
                null,
                new UUID(0, 7),
                "SKU-A",
                new UUID(0, 8),
                new UUID(0, 9),
                "line-1",
                1,
                3,
                null,
                state,
                NOW.minusSeconds(60),
                state == MoveState.CONFIRMED || state == MoveState.RESERVED ? null : NOW.minusSeconds(30),
                0L);
    }
}

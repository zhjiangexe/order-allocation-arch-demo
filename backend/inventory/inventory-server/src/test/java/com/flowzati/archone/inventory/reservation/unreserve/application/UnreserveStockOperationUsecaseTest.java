package com.flowzati.archone.inventory.reservation.unreserve.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.movement.application.enums.StockOperationLifecycleAction;
import com.flowzati.archone.inventory.movement.application.event.StockOperationLifecycleChanged;
import com.flowzati.archone.inventory.movement.application.invocation.UnreserveStockOperationCommand;
import com.flowzati.archone.inventory.movement.application.port.StockOperationLifecycleChangedPublisher;
import com.flowzati.archone.inventory.movement.application.service.StockOperationUnreserveService;
import com.flowzati.archone.inventory.movement.application.store.StockMoveLineStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationStore;
import com.flowzati.archone.inventory.movement.application.usecase.UnreserveStockOperationUsecase;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperation;
import com.flowzati.archone.inventory.movement.domain.entity.StockMoveLine;
import com.flowzati.archone.inventory.movement.domain.enums.MoveState;
import com.flowzati.archone.inventory.movement.domain.enums.MovementAssignmentPolicy;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationDirection;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@DisplayName("Unreserve operation transaction boundary")
class UnreserveStockOperationUsecaseTest {

    private static final UUID STOCK_OPERATION_ID = uuid(1);
    private static final UUID MOVE_ID = uuid(2);
    private static final UUID QUANT_ID = uuid(3);
    private static final UUID OWNER_ID = uuid(4);
    private static final UUID LOCATION_ID = uuid(5);
    private static final UUID DESTINATION_ID = uuid(6);
    private static final Instant CREATED_AT = Instant.parse("2026-08-27T01:00:00Z");
    private static final Instant ASSIGNED_AT = CREATED_AT.plusSeconds(60);
    private static final Instant UNRESERVED_AT = CREATED_AT.plusSeconds(120);

    private StockOperationStore stockOperationStore;
    private StockMoveStore stockMoveStore;
    private StockMoveLineStore stockMoveLineStore;
    private StockQuantStore stockQuantStore;
    private StockOperationLifecycleChangedPublisher lifecyclePublisher;
    private StockOperationRecordStore records;
    private UnreserveStockOperationUsecase usecase;

    @BeforeEach
    void setUp() {
        stockOperationStore = mock(StockOperationStore.class);
        stockMoveStore = mock(StockMoveStore.class);
        stockMoveLineStore = mock(StockMoveLineStore.class);
        stockQuantStore = mock(StockQuantStore.class);
        lifecyclePublisher = mock(StockOperationLifecycleChangedPublisher.class);
        records = mock(StockOperationRecordStore.class);
        usecase = new UnreserveStockOperationUsecase(
                new StockOperationUnreserveService(
                        stockOperationStore, stockMoveStore, stockMoveLineStore, stockQuantStore, records),
                lifecyclePublisher);
    }

    @Test
    @DisplayName("decrements exact counters, deletes current detail and preserves movement identity")
    void unreservesAssignedMovementGroup() {
        StockOperation operation = operation(StockOperationState.ASSIGNED);
        StockMove move = move(MoveState.ASSIGNED);
        StockQuant quant = quant(3);
        given(operation, move, List.of(new StockMoveLine(uuid(10), MOVE_ID, QUANT_ID, 3)));
        when(stockQuantStore.lockByIds(Set.of(QUANT_ID))).thenReturn(List.of(quant));

        assertThat(usecase.execute(new UnreserveStockOperationCommand(STOCK_OPERATION_ID, UNRESERVED_AT)))
                .isTrue();

        assertThat(operation.state()).isEqualTo(StockOperationState.CONFIRMED);
        assertThat(move.getState()).isEqualTo(MoveState.CONFIRMED);
        assertThat(move.getId()).isEqualTo(MOVE_ID);
        assertThat(quant.getReservedQuantity()).isZero();
        verify(stockMoveLineStore).deleteByMoveIds(List.of(MOVE_ID));
        verify(stockMoveStore).saveAll(List.of(move));
        verify(stockOperationStore).save(operation);
        verify(records).save(StockOperationRecord.of(STOCK_OPERATION_ID, StockOperationRecordType.UNRESERVED));
        ArgumentCaptor<StockOperationLifecycleChanged> event =
                ArgumentCaptor.forClass(StockOperationLifecycleChanged.class);
        verify(lifecyclePublisher).publish(event.capture());
        assertThat(event.getValue().action()).isEqualTo(StockOperationLifecycleAction.UNRESERVED);
        assertThat(event.getValue()
                        .snapshot()
                        .moves()
                        .getFirst()
                        .moveLines()
                        .getFirst()
                        .stockQuantId())
                .isEqualTo(QUANT_ID);
        var lockOrder = inOrder(stockOperationStore, stockMoveStore, stockMoveLineStore, stockQuantStore);
        lockOrder.verify(stockOperationStore).lockById(STOCK_OPERATION_ID);
        lockOrder.verify(stockMoveStore).lockByStockOperationIdInIdOrder(STOCK_OPERATION_ID);
        lockOrder.verify(stockMoveLineStore).findByMoveIds(List.of(MOVE_ID));
        lockOrder.verify(stockQuantStore).lockByIds(Set.of(QUANT_ID));
    }

    @Test
    @DisplayName("confirmed group without move lines is an idempotent unreserve replay")
    void replaysAlreadyUnreservedGroup() {
        given(operation(StockOperationState.CONFIRMED), move(MoveState.CONFIRMED), List.of());

        assertThat(usecase.execute(new UnreserveStockOperationCommand(STOCK_OPERATION_ID, UNRESERVED_AT)))
                .isFalse();

        verify(stockQuantStore, never()).lockByIds(any());
        verify(stockMoveLineStore, never()).deleteByMoveIds(any());
        verify(lifecyclePublisher, never()).publish(any());
        verifyNoInteractions(records);
    }

    @Test
    @DisplayName("incomplete assigned coverage is rejected before quant locking")
    void rejectsIncompleteAssignedCoverage() {
        given(operation(StockOperationState.ASSIGNED), move(MoveState.ASSIGNED), List.of());

        assertThatThrownBy(() -> usecase.execute(new UnreserveStockOperationCommand(STOCK_OPERATION_ID, UNRESERVED_AT)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("exactly cover");

        verify(stockQuantStore, never()).lockByIds(any());
    }

    @Test
    @DisplayName("DONE group is terminal and cannot be unreserved")
    void rejectsCompletedGroup() {
        given(
                operation(StockOperationState.DONE),
                move(MoveState.DONE),
                List.of(new StockMoveLine(uuid(10), MOVE_ID, QUANT_ID, 3)));

        assertThatThrownBy(() -> usecase.execute(new UnreserveStockOperationCommand(STOCK_OPERATION_ID, UNRESERVED_AT)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Only an assigned stock operation");
    }

    private void given(StockOperation operation, StockMove move, List<StockMoveLine> lines) {
        when(stockOperationStore.lockById(STOCK_OPERATION_ID)).thenReturn(Optional.of(operation));
        when(stockMoveStore.lockByStockOperationIdInIdOrder(STOCK_OPERATION_ID)).thenReturn(List.of(move));
        when(stockMoveLineStore.findByMoveIds(List.of(MOVE_ID))).thenReturn(lines);
    }

    private static StockOperation operation(StockOperationState state) {
        return new StockOperation(
                STOCK_OPERATION_ID,
                uuid(7),
                StockOperationDirection.OUTBOUND,
                OWNER_ID,
                LOCATION_ID,
                DESTINATION_ID,
                StockOperationSource.primaryOrder(uuid(8).toString()),
                MovementAssignmentPolicy.SHIP_COMPLETE,
                CREATED_AT,
                CREATED_AT.plusSeconds(3600),
                50,
                state,
                0L);
    }

    private static StockMove move(MoveState state) {
        return new StockMove(
                MOVE_ID,
                STOCK_OPERATION_ID,
                null,
                OWNER_ID,
                "SKU-A",
                LOCATION_ID,
                DESTINATION_ID,
                uuid(9).toString(),
                1,
                3,
                null,
                state,
                CREATED_AT,
                state == MoveState.CONFIRMED ? null : ASSIGNED_AT,
                0L);
    }

    private static StockQuant quant(int reserved) {
        return new StockQuant(
                QUANT_ID,
                OWNER_ID,
                LOCATION_ID,
                "SKU-A",
                LocalDate.parse("2026-08-01"),
                LocalDate.parse("2026-12-31"),
                10,
                reserved,
                0L);
    }

    private static UUID uuid(int value) {
        return new UUID(0, value);
    }
}

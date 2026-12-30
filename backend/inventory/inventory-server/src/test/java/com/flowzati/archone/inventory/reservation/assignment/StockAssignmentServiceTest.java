package com.flowzati.archone.inventory.reservation.assignment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.inventory.allocation.application.enums.StockAssignmentOutcome;
import com.flowzati.archone.inventory.allocation.application.event.StockOperationAssigned;
import com.flowzati.archone.inventory.allocation.application.event.StockReservationLost;
import com.flowzati.archone.inventory.allocation.application.port.StockOperationAssignedPublisher;
import com.flowzati.archone.inventory.allocation.application.port.StockReservationLostPublisher;
import com.flowzati.archone.inventory.allocation.application.service.StockAssignmentService;
import com.flowzati.archone.inventory.allocation.application.store.StockAllocationSupplyStore;
import com.flowzati.archone.inventory.allocation.domain.service.ShipCompleteFefoStockAllocationPlanner;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockAllocationSupply;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockQuantSupply;
import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveLineStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationTypeStore;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperation;
import com.flowzati.archone.inventory.movement.domain.entity.StockMoveLine;
import com.flowzati.archone.inventory.movement.domain.entity.StockOperationType;
import com.flowzati.archone.inventory.movement.domain.enums.MoveState;
import com.flowzati.archone.inventory.movement.domain.enums.MovementAssignmentPolicy;
import com.flowzati.archone.inventory.movement.domain.enums.MovementSourceType;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationDirection;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

@DisplayName("Stock allocation committer")
class StockAssignmentServiceTest {

    private static final UUID STOCK_OPERATION_ID = uuid(1);
    private static final UUID OWNER_ID = uuid(2);
    private static final UUID LOCATION_ID = uuid(3);
    private static final UUID DESTINATION_ID = uuid(4);
    private static final UUID STOCK_OPERATION_TYPE_ID = uuid(5);
    private static final UUID FACILITY_ID = uuid(7);
    private static final UUID MOVE_1 = uuid(11);
    private static final UUID MOVE_2 = uuid(12);
    private static final UUID QUANT_1 = uuid(21);
    private static final UUID QUANT_2 = uuid(22);
    private static final Instant ENQUEUED_AT = Instant.parse("2026-08-27T01:00:00Z");
    private static final Instant ASSIGNED_AT = Instant.parse("2026-08-27T02:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-08-27");

    private StockOperationStore stockOperationStore;
    private StockMoveStore stockMoveStore;
    private StockMoveLineStore stockMoveLineStore;
    private StockQuantStore stockQuantStore;
    private StockOperationTypeStore stockOperationTypeStore;
    private CommittableStockStore committableStockStore;
    private StockAllocationSupplyStore stockAllocationSupplyStore;
    private StockOperationAssignedPublisher assignmentPublisher;
    private StockReservationLostPublisher reservationLostPublisher;
    private StockOperationRecordStore records;

    @BeforeEach
    void setUp() {
        stockOperationStore = mock(StockOperationStore.class);
        stockMoveStore = mock(StockMoveStore.class);
        stockMoveLineStore = mock(StockMoveLineStore.class);
        stockQuantStore = mock(StockQuantStore.class);
        stockOperationTypeStore = mock(StockOperationTypeStore.class);
        committableStockStore = mock(CommittableStockStore.class);
        stockAllocationSupplyStore = mock(StockAllocationSupplyStore.class);
        assignmentPublisher = mock(StockOperationAssignedPublisher.class);
        reservationLostPublisher = mock(StockReservationLostPublisher.class);
        records = mock(StockOperationRecordStore.class);
        when(stockOperationTypeStore.findById(STOCK_OPERATION_TYPE_ID))
                .thenReturn(Optional.of(new StockOperationType(
                        STOCK_OPERATION_TYPE_ID,
                        FACILITY_ID,
                        StockOperationDirection.OUTBOUND,
                        "Outbound",
                        LOCATION_ID,
                        DESTINATION_ID)));
    }

    @Test
    @DisplayName("鎖住作業、搬運與整個商品的庫存後，依效期決定儲位並發布結果")
    void assignsReservedOperationFromEarliestExpiry() {
        StockOperation operation = operation(StockOperationState.RESERVED, 1L);
        List<StockMove> moves = moves(MoveState.RESERVED);
        StockQuant first = quant(QUANT_1, 3);
        StockQuant second = quant(QUANT_2, 5);
        persisted(operation, moves, List.of());
        supply(first, second);
        when(stockQuantStore.lockByIds(Set.of(QUANT_1, QUANT_2))).thenReturn(List.of(first, second));

        var result = service().assign(STOCK_OPERATION_ID, TODAY, ASSIGNED_AT);

        assertThat(result.outcome()).isEqualTo(StockAssignmentOutcome.ASSIGNED);
        assertThat(operation.state()).isEqualTo(StockOperationState.ASSIGNED);
        assertThat(moves).allMatch(move -> move.getState() == MoveState.ASSIGNED);
        assertThat(first.getReservedQuantity()).isEqualTo(3);
        assertThat(second.getReservedQuantity()).isEqualTo(3);
        assertThat(result.assignment().orElseThrow().moves().stream()
                        .flatMap(move -> move.moveLines().stream()
                                .map(line -> tuple(move.moveId(), line.stockQuantId(), line.quantity()))))
                .containsExactly(tuple(MOVE_1, QUANT_1, 2), tuple(MOVE_2, QUANT_1, 1), tuple(MOVE_2, QUANT_2, 3));
        ArgumentCaptor<StockOperationAssigned> published = ArgumentCaptor.forClass(StockOperationAssigned.class);
        verify(assignmentPublisher).publish(published.capture());
        assertThat(published.getValue().stockOperationId()).isEqualTo(STOCK_OPERATION_ID);
        assertThat(published.getValue().assignedAt()).isEqualTo(ASSIGNED_AT);
        verifyNoInteractions(reservationLostPublisher);
        ArgumentCaptor<StockOperationRecord> recorded = ArgumentCaptor.forClass(StockOperationRecord.class);
        verify(records).save(recorded.capture());
        assertThat(recorded.getValue().type()).isEqualTo(StockOperationRecordType.LOCATIONS_ASSIGNED);
        assertThat(recorded.getValue().lines())
                .containsExactlyInAnyOrder(
                        new StockOperationRecord.Line(QUANT_1, 2),
                        new StockOperationRecord.Line(QUANT_1, 1),
                        new StockOperationRecord.Line(QUANT_2, 3));

        var locks = inOrder(stockOperationStore, stockMoveStore, committableStockStore, stockAllocationSupplyStore);
        locks.verify(stockOperationStore).lockById(STOCK_OPERATION_ID);
        locks.verify(stockMoveStore).lockByStockOperationIdInIdOrder(STOCK_OPERATION_ID);
        locks.verify(committableStockStore).lockAndFind(OWNER_ID, FACILITY_ID, Set.of("SKU-A"), TODAY);
        locks.verify(stockAllocationSupplyStore).findBySku(OWNER_ID, FACILITY_ID, Set.of("SKU-A"), TODAY);
    }

    @Test
    @DisplayName("貨不夠時整張退回等待，不指定其中一部分")
    void returnsTheWholeOperationToWaitingWhenStockIsShort() {
        StockOperation operation = operation(StockOperationState.RESERVED, 1L);
        List<StockMove> moves = moves(MoveState.RESERVED);
        persisted(operation, moves, List.of());
        supply(quant(QUANT_1, 5));

        var result = service().assign(STOCK_OPERATION_ID, TODAY, ASSIGNED_AT);

        assertThat(result.outcome()).isEqualTo(StockAssignmentOutcome.WAITING_FOR_STOCK);
        assertThat(operation.state()).isEqualTo(StockOperationState.CONFIRMED);
        assertThat(moves).allMatch(move -> move.getState() == MoveState.CONFIRMED);
        verify(reservationLostPublisher)
                .publish(new StockReservationLost(STOCK_OPERATION_ID, operation.source(), ASSIGNED_AT));
        verify(stockMoveLineStore, never()).saveAll(any());
        verify(records).save(StockOperationRecord.of(STOCK_OPERATION_ID, StockOperationRecordType.RESERVATION_LOST));
        verifyNoInteractions(stockQuantStore, assignmentPublisher);
    }

    @Test
    @DisplayName("重送時發布同一份結果，不再佔用一次庫存")
    void republishesTheCommittedAssignment() {
        persisted(
                operation(StockOperationState.ASSIGNED, 2L),
                moves(MoveState.ASSIGNED),
                List.of(
                        new StockMoveLine(uuid(201), MOVE_1, QUANT_1, 2),
                        new StockMoveLine(uuid(202), MOVE_2, QUANT_2, 4)));
        List<StockQuant> quants = List.of(quant(QUANT_1, 3), quant(QUANT_2, 5));
        when(stockQuantStore.findByIds(List.of(QUANT_1, QUANT_2))).thenReturn(quants);

        var result = service().assign(STOCK_OPERATION_ID, TODAY, ASSIGNED_AT.plusSeconds(30));

        assertThat(result.assignment().orElseThrow().assignedAt()).isEqualTo(ASSIGNED_AT);
        verify(assignmentPublisher).publish(any());
        verifyNoInteractions(records);
        verify(stockQuantStore, never()).save(any());
        verify(stockMoveLineStore, never()).saveAll(any());
    }

    @Test
    @DisplayName("已退回等待的作業收到重送時，再通知一次停止派工")
    void repeatsTheLostNotificationWhileWaiting() {
        persisted(operation(StockOperationState.CONFIRMED, 2L), moves(MoveState.CONFIRMED), List.of());

        assertThat(service().assign(STOCK_OPERATION_ID, TODAY, ASSIGNED_AT).outcome())
                .isEqualTo(StockAssignmentOutcome.WAITING_FOR_STOCK);

        verify(reservationLostPublisher).publish(any());
        verifyNoInteractions(stockQuantStore, assignmentPublisher, records);
    }

    @ParameterizedTest
    @EnumSource(
            value = StockOperationState.class,
            names = {"DONE", "CANCELLED"})
    @DisplayName("已取消或已出貨的作業不指定儲位，也不通知")
    void ignoresClosedOperations(StockOperationState state) {
        persisted(operation(state, 2L), moves(MoveState.valueOf(state.name())), List.of());

        assertThat(service().assign(STOCK_OPERATION_ID, TODAY, ASSIGNED_AT).outcome())
                .isEqualTo(StockAssignmentOutcome.CLOSED);

        verifyNoInteractions(stockQuantStore, assignmentPublisher, reservationLostPublisher);
    }

    private void persisted(StockOperation operation, List<StockMove> moves, List<StockMoveLine> lines) {
        when(stockOperationStore.lockById(STOCK_OPERATION_ID)).thenReturn(Optional.of(operation));
        when(stockMoveStore.lockByStockOperationIdInIdOrder(STOCK_OPERATION_ID)).thenReturn(moves);
        when(stockMoveLineStore.findByMoveIds(List.of(MOVE_1, MOVE_2))).thenReturn(lines);
    }

    private void supply(StockQuant... quants) {
        when(stockAllocationSupplyStore.findBySku(OWNER_ID, FACILITY_ID, Set.of("SKU-A"), TODAY))
                .thenReturn(StockAllocationSupply.of(
                        OWNER_ID,
                        FACILITY_ID,
                        Map.of(
                                "SKU-A",
                                Stream.of(quants)
                                        .map(quant -> new StockQuantSupply(
                                                quant.getId(),
                                                OWNER_ID,
                                                LOCATION_ID,
                                                "SKU-A",
                                                quant.getInDate(),
                                                quant.getExpiryDate(),
                                                quant.getOnHandQuantity()))
                                        .toList())));
    }

    private StockAssignmentService service() {
        return new StockAssignmentService(
                stockOperationStore,
                stockMoveStore,
                stockMoveLineStore,
                stockQuantStore,
                stockOperationTypeStore,
                committableStockStore,
                stockAllocationSupplyStore,
                records,
                new ShipCompleteFefoStockAllocationPlanner(),
                assignmentPublisher,
                reservationLostPublisher);
    }

    private static StockOperation operation(StockOperationState state, Long version) {
        return new StockOperation(
                STOCK_OPERATION_ID,
                STOCK_OPERATION_TYPE_ID,
                StockOperationDirection.OUTBOUND,
                OWNER_ID,
                LOCATION_ID,
                DESTINATION_ID,
                new StockOperationSource(MovementSourceType.ORDER, uuid(6).toString(), "PRIMARY"),
                MovementAssignmentPolicy.SHIP_COMPLETE,
                ENQUEUED_AT,
                ENQUEUED_AT.plusSeconds(3600),
                50,
                state,
                version);
    }

    private static List<StockMove> moves(MoveState state) {
        Instant assignedAt = state == MoveState.ASSIGNED || state == MoveState.DONE ? ASSIGNED_AT : null;
        return List.of(
                move(MOVE_1, uuid(61), 1, "SKU-A", 2, state, assignedAt, 1L),
                move(MOVE_2, uuid(62), 2, "SKU-A", 4, state, assignedAt, 1L));
    }

    private static StockMove move(
            UUID moveId,
            UUID sourceLineId,
            int sequence,
            String skuCode,
            int quantity,
            MoveState state,
            Instant assignedAt,
            Long version) {
        return new StockMove(
                moveId,
                STOCK_OPERATION_ID,
                null,
                OWNER_ID,
                skuCode,
                LOCATION_ID,
                DESTINATION_ID,
                sourceLineId.toString(),
                sequence,
                quantity,
                state,
                ENQUEUED_AT,
                assignedAt,
                version);
    }

    private static StockQuant quant(UUID id, int quantity) {
        return new StockQuant(
                id,
                OWNER_ID,
                LOCATION_ID,
                "SKU-A",
                LocalDate.parse("2026-08-01"),
                LocalDate.parse("2026-12-31"),
                quantity,
                0,
                0L);
    }

    private static UUID uuid(long value) {
        return new UUID(0, value);
    }
}

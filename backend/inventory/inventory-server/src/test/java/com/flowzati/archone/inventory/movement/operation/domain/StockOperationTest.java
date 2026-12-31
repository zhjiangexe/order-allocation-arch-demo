package com.flowzati.archone.inventory.movement.operation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperation;
import com.flowzati.archone.inventory.movement.domain.enums.MovementAssignmentPolicy;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationDirection;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("StockOperation 狀態")
class StockOperationTest {

    private static final Instant ENQUEUED_AT = Instant.parse("2026-08-01T07:00:00Z");
    private static final Instant DISPATCH_BY = Instant.parse("2026-08-01T08:00:00Z");

    @Test
    @DisplayName("作業單建立即確認，保留並指定儲位後可執行，完成後不得取消")
    void followsTheReachableWarehouseLifecycle() {
        StockOperation operation = confirmedOperation();

        assertThat(operation.state()).isEqualTo(StockOperationState.CONFIRMED);
        assertThat(operation.reserve()).isTrue();
        assertThat(operation.state()).isEqualTo(StockOperationState.RESERVED);
        assertThat(operation.assign()).isTrue();
        assertThat(operation.state()).isEqualTo(StockOperationState.ASSIGNED);
        assertThat(operation.complete()).isTrue();
        assertThat(operation.state()).isEqualTo(StockOperationState.DONE);
        assertThatThrownBy(operation::cancel)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("completed operation");
    }

    @Test
    @DisplayName("等待、已保留或已指定的作業單都可以取消")
    void cancelsBeforeCompletion() {
        StockOperation waiting = confirmedOperation();
        StockOperation reserved = confirmedOperation();
        reserved.reserve();
        StockOperation ready = confirmedOperation();
        ready.reserve();
        ready.assign();

        assertThat(waiting.cancel()).isTrue();
        assertThat(reserved.cancel()).isTrue();
        assertThat(ready.cancel()).isTrue();
        assertThat(waiting.state()).isEqualTo(StockOperationState.CANCELLED);
        assertThat(ready.state()).isEqualTo(StockOperationState.CANCELLED);
    }

    @Test
    @DisplayName("不能跳過配貨直接完成")
    void rejectsCompletionBeforeAssignment() {
        assertThatThrownBy(() -> confirmedOperation().complete())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Only an assigned operation");
    }

    @Test
    @DisplayName("出貨必須先保留數量才能指定儲位")
    void requiresReservationBeforeOutboundAssignment() {
        StockOperation operation = confirmedOperation();

        assertThatThrownBy(operation::assign).isInstanceOf(IllegalStateException.class);
        assertThat(operation.reserve()).isTrue();
        assertThat(operation.reserve()).isFalse();
        assertThat(operation.assign()).isTrue();
        assertThatThrownBy(operation::reserve).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("已保留或已指定的作業都可以退回等待，完成後不行")
    void unreservesBeforeCompletion() {
        StockOperation operation = confirmedOperation();

        assertThat(operation.unreserve()).isFalse();
        operation.reserve();
        assertThat(operation.unreserve()).isTrue();
        assertThat(operation.state()).isEqualTo(StockOperationState.CONFIRMED);

        operation.reserve();
        operation.assign();
        assertThat(operation.unreserve()).isTrue();
        assertThat(operation.state()).isEqualTo(StockOperationState.CONFIRMED);

        operation.reserve();
        operation.assign();
        operation.complete();
        assertThatThrownBy(operation::unreserve).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("出貨單收回時，已指定儲位的作業退回已保留；其他狀態不能拿掉儲位")
    void unassignsOnlyAnAssignedOperation() {
        StockOperation operation = confirmedOperation();

        assertThatThrownBy(operation::unassign).isInstanceOf(IllegalStateException.class);
        operation.reserve();
        assertThat(operation.unassign()).isFalse();

        operation.assign();
        assertThat(operation.unassign()).isTrue();
        assertThat(operation.state()).isEqualTo(StockOperationState.RESERVED);
        assertThat(operation.assign()).isTrue();

        operation.complete();
        assertThatThrownBy(operation::unassign).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("source identity、policy 與 enqueue time 是 registration replay 的 immutable content")
    void comparesOnlyImmutableRegistrationContent() {
        StockOperation original = confirmedOperation();
        StockOperation equalRetry =
                canonicalOperation(IdGenerator.nextId(), StockOperationSource.primaryOrder("ORDER-1"), 50);
        StockOperation drifted =
                canonicalOperation(IdGenerator.nextId(), StockOperationSource.primaryOrder("ORDER-1"), 51);

        original.reserve();

        assertThat(original.source()).isEqualTo(StockOperationSource.primaryOrder("ORDER-1"));
        assertThat(original.assignmentPolicy()).isEqualTo(MovementAssignmentPolicy.SHIP_COMPLETE);
        assertThat(original.enqueuedAt()).isEqualTo(ENQUEUED_AT);
        assertThat(original.hasSameRegistrationContent(equalRetry)).isTrue();
        assertThat(original.hasSameRegistrationContent(drifted)).isFalse();
    }

    private StockOperation confirmedOperation() {
        return canonicalOperation(IdGenerator.nextId(), StockOperationSource.primaryOrder("ORDER-1"), 50);
    }

    private StockOperation canonicalOperation(
            java.util.UUID stockOperationId, StockOperationSource source, int releasePriority) {
        return StockOperation.confirmedStockConsumption(
                stockOperationId,
                new java.util.UUID(0, 1),
                StockOperationDirection.OUTBOUND,
                new java.util.UUID(0, 2),
                source,
                new java.util.UUID(0, 3),
                new java.util.UUID(0, 4),
                MovementAssignmentPolicy.SHIP_COMPLETE,
                ENQUEUED_AT,
                DISPATCH_BY,
                releasePriority);
    }
}

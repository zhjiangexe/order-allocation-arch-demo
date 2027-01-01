package com.flowzati.archone.inventory.movement.operation.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.enums.MoveState;
import com.flowzati.archone.inventory.movement.domain.valueobject.ExpiryRequirement;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.mapper.StockMoveMapper;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Stock move persistence mapping")
class StockMoveMapperTest {

    @Test
    @DisplayName("source-agnostic inbound move 以 operation identity 完整往返持久化邊界")
    void shouldRoundTripAnInboundMoveWithoutSourceLineIdentity() {
        StockMove inbound = new StockMove(
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                null,
                IdGenerator.nextId(),
                "SKU-1",
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                null,
                null,
                7,
                ExpiryRequirement.of(30, LocalDate.parse("2026-08-10")),
                MoveState.CONFIRMED,
                Instant.parse("2026-08-03T01:00:00Z"),
                null,
                0L);

        StockMove restored = StockMoveMapper.toDomain(StockMoveMapper.toEntity(inbound));

        assertThat(restored.getStockOperationId()).isEqualTo(inbound.getStockOperationId());
        assertThat(restored.getSourceLineId()).isNull();
        assertThat(restored.getLineSequence()).isNull();
        assertThat(restored.getId()).isEqualTo(inbound.getId());
        assertThat(restored.getOwnerId()).isEqualTo(inbound.getOwnerId());
        assertThat(restored.getSkuCode()).isEqualTo("SKU-1");
        assertThat(restored.getDemandQuantity()).isEqualTo(7);
        assertThat(restored.getExpiryRequirement()).isEqualTo(new ExpiryRequirement(30, LocalDate.parse("2026-09-09")));
        assertThat(restored.getCreatedAt()).isEqualTo(inbound.getCreatedAt());
    }

    @Test
    @DisplayName("更正庫存的搬運沒有作業單，存回來仍記得是哪一次更正")
    void shouldRoundTripACorrectionMove() {
        StockMove correction = StockMove.completedWithoutOperation(
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                "SKU-1",
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                4,
                Instant.parse("2026-08-03T01:00:00Z"));

        StockMove restored = StockMoveMapper.toDomain(StockMoveMapper.toEntity(correction));

        assertThat(restored.getStockOperationId()).isNull();
        assertThat(restored.getReferenceId()).isEqualTo(correction.getReferenceId());
        assertThat(restored.getState()).isEqualTo(MoveState.DONE);
    }
}

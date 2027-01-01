package com.flowzati.archone.outbound.picking.infrastructure.persistence.jpa.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import com.flowzati.archone.outbound.picking.domain.enums.PickShortageReason;
import com.flowzati.archone.outbound.picking.domain.valueobject.PickConfirmation;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PickingWorkMapperTest {

    @Test
    void roundTripsTheCompletePickingWorkAggregateGraph() {
        PickTask firstTask = new PickTask(id(4), id(5), id(6), "SKU-A", id(7), 3, LocalDate.of(2027, 3, 1), true);
        PickTask secondTask = new PickTask(id(8), id(9), id(10), "SKU-B", id(11), 2, null, false);
        PickingWork work = new PickingWork(id(1), id(2), List.of(firstTask, secondTask));
        Instant startedAt = Instant.parse("2026-08-20T00:55:00Z");
        work.start(id(20), startedAt);
        work.confirmPick(
                firstTask.id(),
                new PickConfirmation(
                        id(20),
                        null,
                        null,
                        3,
                        true,
                        LocalDate.of(2027, 3, 1),
                        "標籤破損",
                        null,
                        startedAt.plusSeconds(300)));

        work.confirmPick(
                secondTask.id(),
                new PickConfirmation(
                        id(20), id(11), "SKU-B", 1, false, null, null, PickShortageReason.DAMAGED, startedAt));
        work.pause(id(20), "暫放架 3");

        PickingWork restored = PickingWorkMapper.toDomain(PickingWorkMapper.toEntity(work));

        assertThat(restored).usingRecursiveComparison().isEqualTo(work);
    }

    private static UUID id(long value) {
        return new UUID(0, value);
    }
}

package com.flowzati.archone.outbound.testsupport;

import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.picking.domain.enums.PickingWorkStatus;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class InMemoryPickingWorkStore implements PickingWorkStore {

    private final Map<UUID, PickingWork> works = new LinkedHashMap<>();

    @Override
    public Optional<PickingWork> findById(UUID pickingWorkId) {
        return Optional.ofNullable(works.get(pickingWorkId));
    }

    @Override
    public Optional<PickingWork> findByShipmentId(UUID shipmentId) {
        return works.values().stream()
                .filter(work -> work.shipmentId().equals(shipmentId))
                .findFirst();
    }

    @Override
    public Optional<PickingWork> findByPickTaskId(UUID pickTaskId) {
        return works.values().stream()
                .filter(work ->
                        work.pickTasks().stream().anyMatch(task -> task.id().equals(pickTaskId)))
                .findFirst();
    }

    @Override
    public List<UUID> findShipmentIdsWithOpenWork(int limit) {
        return works.values().stream()
                .filter(work -> work.status() == PickingWorkStatus.OPEN)
                .map(PickingWork::shipmentId)
                .limit(limit)
                .toList();
    }

    @Override
    public void save(PickingWork pickingWork) {
        works.put(pickingWork.id(), pickingWork);
    }

    @Override
    public void delete(PickingWork pickingWork) {
        works.remove(pickingWork.id());
    }

    public List<PickingWork> all() {
        return List.copyOf(works.values());
    }
}

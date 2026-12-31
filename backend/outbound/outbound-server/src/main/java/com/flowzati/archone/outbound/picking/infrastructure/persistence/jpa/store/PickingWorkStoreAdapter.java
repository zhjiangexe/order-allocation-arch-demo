package com.flowzati.archone.outbound.picking.infrastructure.persistence.jpa.store;

import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.picking.domain.enums.PickingWorkStatus;
import com.flowzati.archone.outbound.picking.infrastructure.persistence.jpa.mapper.PickingWorkMapper;
import com.flowzati.archone.outbound.picking.infrastructure.persistence.jpa.model.PickingWorkEntity;
import com.flowzati.archone.outbound.picking.infrastructure.persistence.jpa.repository.JpaPickingWorkRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PickingWorkStoreAdapter implements PickingWorkStore {

    private final JpaPickingWorkRepository repository;

    public PickingWorkStoreAdapter(JpaPickingWorkRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PickingWork> findById(UUID pickingWorkId) {
        return repository.findById(pickingWorkId).map(PickingWorkMapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PickingWork> findByShipmentId(UUID shipmentId) {
        return repository.findByShipmentId(shipmentId).map(PickingWorkMapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PickingWork> findByPickTaskId(UUID pickTaskId) {
        return repository.findByPickTaskId(pickTaskId).map(PickingWorkMapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> findShipmentIdsWithOpenWork(int limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("Open PickingWork limit must be positive");
        }
        return repository.findShipmentIdsByStatus(PickingWorkStatus.OPEN, PageRequest.of(0, limit));
    }

    @Override
    @Transactional
    public void save(PickingWork work) {
        PickingWorkEntity entity = repository
                .findById(work.id())
                .map(existing -> {
                    PickingWorkMapper.updateEntity(existing, work);
                    return existing;
                })
                .orElseGet(() -> PickingWorkMapper.toEntity(work));
        repository.save(entity);
    }

    @Override
    @Transactional
    public void delete(PickingWork work) {
        repository.findById(work.id()).ifPresent(repository::delete);
    }
}

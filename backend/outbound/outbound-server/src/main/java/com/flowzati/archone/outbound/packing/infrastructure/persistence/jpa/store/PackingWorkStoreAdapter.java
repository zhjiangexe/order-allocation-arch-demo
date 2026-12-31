package com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.store;

import com.flowzati.archone.outbound.packing.application.store.PackingWorkStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.PackingWork;
import com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.mapper.PackingWorkMapper;
import com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.model.PackingWorkEntity;
import com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.repository.JpaPackingWorkRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PackingWorkStoreAdapter implements PackingWorkStore {

    private final JpaPackingWorkRepository repository;

    public PackingWorkStoreAdapter(JpaPackingWorkRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PackingWork> findByShipmentId(UUID shipmentId) {
        return repository.findByShipmentId(shipmentId).map(PackingWorkMapper::toDomain);
    }

    /** 鎖要撐到呼叫端的交易結束，所以一定要在交易內呼叫。 */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<PackingWork> lockByShipmentId(UUID shipmentId) {
        return repository.lockByShipmentId(shipmentId).map(PackingWorkMapper::toDomain);
    }

    @Override
    @Transactional
    public void save(PackingWork work) {
        PackingWorkEntity entity = repository
                .findById(work.id())
                .map(existing -> {
                    PackingWorkMapper.updateEntity(existing, work);
                    return existing;
                })
                .orElseGet(() -> PackingWorkMapper.toEntity(work));
        repository.save(entity);
    }
}

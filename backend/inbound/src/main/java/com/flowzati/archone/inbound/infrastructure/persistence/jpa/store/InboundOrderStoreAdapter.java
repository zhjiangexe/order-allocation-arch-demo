package com.flowzati.archone.inbound.infrastructure.persistence.jpa.store;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.enums.PutawayStatus;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.mapper.InboundOrderMapper;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.repository.JpaInboundOrderRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class InboundOrderStoreAdapter implements InboundOrderStore {

    private final JpaInboundOrderRepository repository;

    public InboundOrderStoreAdapter(JpaInboundOrderRepository repository) {
        this.repository = repository;
    }

    @Override
    public void save(InboundOrder order) {
        repository.save(InboundOrderMapper.toEntity(order));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InboundOrder> findById(UUID inboundOrderId) {
        return repository.findById(inboundOrderId).map(InboundOrderMapper::toDomain);
    }

    @Override
    @Transactional
    public Optional<InboundOrder> findByIdForUpdate(UUID inboundOrderId) {
        return repository.findLockedById(inboundOrderId).map(InboundOrderMapper::toDomain);
    }

    @Override
    public boolean existsArrival(UUID arrivalId) {
        return repository.existsArrival(arrivalId);
    }

    @Override
    public boolean existsPutaway(UUID putawayId) {
        return repository.existsPutaway(putawayId);
    }

    @Override
    public Optional<UUID> findIdByPutawayId(UUID putawayId) {
        return repository.findIdByPutawayId(putawayId);
    }

    @Override
    public List<UUID> findPutawayIdsUpdatingStockSince(Instant startedAtOrBefore) {
        return repository.findPutawayIds(PutawayStatus.STOCK_UPDATING, startedAtOrBefore);
    }

    @Override
    public boolean existsByExternalOrderNo(UUID ownerId, String externalOrderNo) {
        return repository.existsByOwnerIdAndExternalOrderNo(ownerId, externalOrderNo);
    }

    @Override
    @Transactional(readOnly = true)
    public List<InboundOrder> findRecent(AccessibleOwners owners, String externalOrderNo, int limit) {
        return repository
                .findRecent(owners.unrestricted(), owners.ownerIds(), externalOrderNo, Limit.of(limit))
                .stream()
                .map(InboundOrderMapper::toDomain)
                .toList();
    }
}

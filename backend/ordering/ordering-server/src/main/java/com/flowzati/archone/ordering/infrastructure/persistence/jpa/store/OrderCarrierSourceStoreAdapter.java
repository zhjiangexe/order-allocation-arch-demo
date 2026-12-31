package com.flowzati.archone.ordering.infrastructure.persistence.jpa.store;

import com.flowzati.archone.ordering.application.store.OrderCarrierSourceStore;
import com.flowzati.archone.ordering.infrastructure.persistence.jpa.repository.JpaOrderCarrierSourceRepository;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class OrderCarrierSourceStoreAdapter implements OrderCarrierSourceStore {

    private final JpaOrderCarrierSourceRepository repository;

    public OrderCarrierSourceStoreAdapter(JpaOrderCarrierSourceRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean isAvailable(UUID carrierId) {
        return repository.existsById(carrierId);
    }
}

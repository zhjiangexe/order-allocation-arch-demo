package com.flowzati.archone.ordering.infrastructure.persistence.jpa.store;

import com.flowzati.archone.ordering.application.result.OrderProductSource;
import com.flowzati.archone.ordering.application.store.OrderProductSourceStore;
import com.flowzati.archone.ordering.infrastructure.persistence.jpa.repository.JpaOrderProductSourceRepository;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;

@Repository
public class OrderProductSourceStoreAdapter implements OrderProductSourceStore {

    private final JpaOrderProductSourceRepository repository;

    public OrderProductSourceStoreAdapter(JpaOrderProductSourceRepository repository) {
        this.repository = repository;
    }

    @Override
    public Map<String, OrderProductSource> findBySkuCode(UUID ownerId, Collection<String> skuCodes) {
        return repository.findByOwnerIdAndSkuCodeIn(ownerId, skuCodes).stream()
                .map(source -> new OrderProductSource(
                        source.getSkuCode(), source.hasExpiryDate(), source.getMinRemainingDays()))
                .collect(Collectors.toMap(OrderProductSource::skuCode, Function.identity()));
    }
}

package com.flowzati.archone.inventory.allocation.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.inventory.allocation.application.store.MixedExpiryLocationStore;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class MixedExpiryLocationStoreAdapter implements MixedExpiryLocationStore {

    private static final String SQL = """
      SELECT assigned.id
        FROM stock_quants assigned
       WHERE assigned.id IN (:stockQuantIds)
         AND EXISTS (
             SELECT 1
               FROM stock_quants other
              WHERE other.owner_id = assigned.owner_id
                AND other.location_id = assigned.location_id
                AND other.sku_code = assigned.sku_code
                AND other.on_hand_quantity > 0
                AND other.expiry_date IS DISTINCT FROM assigned.expiry_date)
      """;

    private final JdbcClient jdbcClient;

    public MixedExpiryLocationStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Set<UUID> findStockQuantsStoredWithAnotherExpiry(Collection<UUID> stockQuantIds) {
        if (stockQuantIds.isEmpty()) {
            return Set.of();
        }
        return jdbcClient
                .sql(SQL)
                .param("stockQuantIds", stockQuantIds)
                .query(UUID.class)
                .set();
    }
}

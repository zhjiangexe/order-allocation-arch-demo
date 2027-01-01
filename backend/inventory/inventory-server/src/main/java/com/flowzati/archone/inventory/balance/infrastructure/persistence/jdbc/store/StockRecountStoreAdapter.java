package com.flowzati.archone.inventory.balance.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.balance.application.store.StockRecountStore;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class StockRecountStoreAdapter implements StockRecountStore {

    private static final String INSERT = """
      INSERT INTO stock_recounts (id, owner_id, location_id, sku_code, opened_at)
      VALUES (:id, :ownerId, :locationId, :skuCode, :openedAt)
          ON CONFLICT (owner_id, location_id, sku_code) WHERE closed_at IS NULL DO NOTHING
      """;

    private static final String FIND_OPEN = """
      SELECT id
        FROM stock_recounts
       WHERE owner_id = :ownerId
         AND location_id = :locationId
         AND sku_code = :skuCode
         AND closed_at IS NULL
      """;

    private final JdbcClient jdbcClient;

    public StockRecountStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID openIfAbsent(UUID ownerId, UUID locationId, String skuCode, Instant openedAt) {
        jdbcClient
                .sql(INSERT)
                .param("id", IdGenerator.nextId())
                .param("ownerId", ownerId)
                .param("locationId", locationId)
                .param("skuCode", skuCode)
                .param("openedAt", Timestamp.from(openedAt))
                .update();
        return jdbcClient
                .sql(FIND_OPEN)
                .param("ownerId", ownerId)
                .param("locationId", locationId)
                .param("skuCode", skuCode)
                .query(UUID.class)
                .single();
    }
}

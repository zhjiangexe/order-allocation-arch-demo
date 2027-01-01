package com.flowzati.archone.outbound.putback.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.putback.application.store.PutbackLocationSourceStore;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 只讀 Inventory 發布給 Outbound 的 {@code putback_location_sources} view，不直接讀儲位資料表。 */
@Repository
public class PutbackLocationSourceStoreAdapter implements PutbackLocationSourceStore {

    private final JdbcClient jdbcClient;

    public PutbackLocationSourceStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public boolean existsInFacility(UUID facilityId, UUID locationId) {
        return jdbcClient
                .sql("""
                  SELECT EXISTS (
                    SELECT 1
                      FROM putback_location_sources
                     WHERE location_id = :locationId AND facility_id = :facilityId)
                  """)
                .param("locationId", locationId)
                .param("facilityId", facilityId)
                .query(Boolean.class)
                .single();
    }
}

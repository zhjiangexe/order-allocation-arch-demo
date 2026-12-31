package com.flowzati.archone.outbound.packing.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.packing.application.store.PackingCarrierSourceStore;
import com.flowzati.archone.outbound.packing.domain.valueobject.CarrierRequirements;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 只讀 Logistics Data 發布給 Outbound 的 {@code packing_carrier_sources} view，不直接讀物流商資料表。 */
@Repository
public class PackingCarrierSourceStoreAdapter implements PackingCarrierSourceStore {

    private final JdbcClient jdbcClient;

    public PackingCarrierSourceStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<CarrierRequirements> findByCarrierId(UUID carrierId) {
        return jdbcClient
                .sql("""
                  SELECT weight_required, shared_tracking_no_allowed
                    FROM packing_carrier_sources
                   WHERE carrier_id = :carrierId
                  """)
                .param("carrierId", carrierId)
                .query((row, ignored) -> new CarrierRequirements(
                        row.getBoolean("weight_required"), row.getBoolean("shared_tracking_no_allowed")))
                .optional();
    }
}

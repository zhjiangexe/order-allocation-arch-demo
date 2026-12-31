package com.flowzati.archone.outbound.shipment.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.shipment.application.result.ShipmentOrderSource;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentOrderSourceStore;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 只讀 Ordering 發布給 Outbound 的 {@code shipment_order_sources} view，不直接讀訂單資料表。 */
@Repository
public class ShipmentOrderSourceStoreAdapter implements ShipmentOrderSourceStore {

    private final JdbcClient jdbcClient;

    public ShipmentOrderSourceStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<ShipmentOrderSource> findByOrderId(UUID orderId) {
        return jdbcClient
                .sql("SELECT external_order_no FROM shipment_order_sources WHERE order_id = :orderId")
                .param("orderId", orderId)
                .query((row, ignored) -> new ShipmentOrderSource(row.getString("external_order_no")))
                .optional();
    }
}

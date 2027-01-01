package com.flowzati.archone.inventory.balance.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.inventory.balance.application.result.ShortDatedStockView;
import com.flowzati.archone.inventory.balance.application.store.ShortDatedStockViewStore;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ShortDatedStockViewStoreAdapter implements ShortDatedStockViewStore {

    private final JdbcClient jdbcClient;

    public ShortDatedStockViewStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public List<ShortDatedStockView> findShortDatedOn(UUID ownerId, LocalDate day) {
        return jdbcClient
                .sql("""
                SELECT quant.id, location.facility_id, quant.location_id, quant.sku_code, quant.expiry_date,
                       product.min_remaining_days, quant.on_hand_quantity, quant.reserved_quantity
                  FROM stock_quants quant
                  JOIN stock_locations location ON location.id = quant.location_id
                  JOIN short_dated_product_sources product
                    ON product.owner_id = quant.owner_id AND product.sku_code = quant.sku_code
                 WHERE quant.owner_id = :ownerId
                   AND quant.on_hand_quantity > 0
                   AND quant.expiry_date < CAST(:day AS DATE) + product.min_remaining_days
                 ORDER BY quant.expiry_date, quant.sku_code, location.facility_id, quant.location_id, quant.id
                """)
                .param("ownerId", ownerId)
                .param("day", day)
                .query((row, ignored) -> new ShortDatedStockView(
                        row.getObject("id", UUID.class),
                        row.getObject("facility_id", UUID.class),
                        row.getObject("location_id", UUID.class),
                        row.getString("sku_code"),
                        row.getObject("expiry_date", LocalDate.class),
                        row.getInt("min_remaining_days"),
                        row.getInt("on_hand_quantity"),
                        row.getInt("reserved_quantity")))
                .list();
    }
}

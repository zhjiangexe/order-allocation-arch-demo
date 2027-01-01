package com.flowzati.archone.inventory.balance.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.inventory.balance.application.result.StockQuantView;
import com.flowzati.archone.inventory.balance.application.store.StockQuantViewStore;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Operator-facing balance projection, isolated from quant command persistence and planner eligibility rules. */
@Repository
public class StockQuantViewStoreAdapter implements StockQuantViewStore {

    private static final String SELECT = """
      SELECT id, location_id, sku_code, in_date, expiry_date, on_hand_quantity, reserved_quantity,
             EXISTS (SELECT 1 FROM stock_recounts recount
                      WHERE recount.owner_id = stock_quants.owner_id
                        AND recount.location_id = stock_quants.location_id
                        AND recount.sku_code = stock_quants.sku_code
                        AND recount.closed_at IS NULL) AS awaiting_recount
        FROM stock_quants
       WHERE owner_id = ?
         AND %s
       ORDER BY sku_code, expiry_date, in_date, id
      """;
    private static final String IN_LOCATION = SELECT.formatted("location_id = ?");
    private static final String IN_FACILITY =
            SELECT.formatted("location_id IN (SELECT id FROM stock_locations WHERE facility_id = ?)");

    private final JdbcClient jdbcClient;

    public StockQuantViewStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public List<StockQuantView> findBatchesInLocation(UUID ownerId, UUID locationId) {
        return find(IN_LOCATION, ownerId, locationId);
    }

    @Override
    public List<StockQuantView> findBatchesInFacility(UUID ownerId, UUID facilityId) {
        return find(IN_FACILITY, ownerId, facilityId);
    }

    private List<StockQuantView> find(String sql, UUID ownerId, UUID placeId) {
        return List.copyOf(jdbcClient
                .sql(sql)
                .param(ownerId)
                .param(placeId)
                .query((row, rowNumber) -> new StockQuantView(
                        row.getObject("id", UUID.class),
                        row.getObject("location_id", UUID.class),
                        row.getString("sku_code"),
                        row.getObject("in_date", LocalDate.class),
                        row.getObject("expiry_date", LocalDate.class),
                        row.getInt("on_hand_quantity"),
                        row.getInt("reserved_quantity"),
                        row.getBoolean("awaiting_recount")))
                .list());
    }
}

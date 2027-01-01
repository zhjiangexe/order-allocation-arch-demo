package com.flowzati.archone.inventory.movement.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.inventory.movement.application.result.CommittableStockView;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class CommittableStockStoreAdapter implements CommittableStockStore {

    /** 排序與 {@code StockWriteOrder} 相同；所有交易用同一個順序上鎖才不會互相等待。 */
    private static final String LOCK = """
      SELECT id
        FROM stock_quants
       WHERE owner_id = :ownerId
         AND location_id IN (SELECT id FROM stock_locations WHERE facility_id = :facilityId)
         AND sku_code IN (:skuCodes)
       ORDER BY sku_code, expiry_date, in_date, id
         FOR UPDATE
      """;

    private static final String LOCK_SAME_SKU = """
      SELECT sibling.id
        FROM stock_quants sibling
        JOIN stock_locations sibling_location ON sibling_location.id = sibling.location_id
        JOIN stock_quants quant ON quant.owner_id = sibling.owner_id AND quant.sku_code = sibling.sku_code
        JOIN stock_locations location
          ON location.id = quant.location_id AND location.facility_id = sibling_location.facility_id
       WHERE quant.id = :stockQuantId
       ORDER BY sibling.sku_code, sibling.expiry_date, sibling.in_date, sibling.id
         FOR UPDATE OF sibling
      """;

    private static final String COMMITTABLE = """
      WITH unassigned AS (
        SELECT sku_code, SUM(on_hand_quantity - reserved_quantity) AS quantity
          FROM allocatable_stock_quants
         WHERE owner_id = :ownerId
           AND facility_id = :facilityId
           AND (expiry_date IS NULL OR expiry_date >= :today)
           %1$s
         GROUP BY sku_code
      ), reserved AS (
        -- 揀貨時缺、在等補貨的數量也算已經答應：補到的貨先給它們，不能答應給新的訂單。
        SELECT move.sku_code, SUM(COALESCE(shortage.quantity, move.demand_quantity)) AS quantity
          FROM stock_moves move
          JOIN stock_operations operation ON operation.id = move.stock_operation_id
          JOIN stock_operation_types operation_type ON operation_type.id = operation.stock_operation_type_id
          LEFT JOIN stock_pick_shortages shortage ON shortage.move_id = move.id AND shortage.status = 'WAITING'
         WHERE move.owner_id = :ownerId
           AND (move.state = 'RESERVED' OR shortage.move_id IS NOT NULL)
           AND operation_type.facility_id = :facilityId
           %2$s
         GROUP BY move.sku_code
      )
      SELECT sku_code,
             COALESCE(reserved.quantity, 0) AS reserved_quantity,
             COALESCE(unassigned.quantity, 0) - COALESCE(reserved.quantity, 0) AS committable_quantity
        FROM unassigned
        FULL JOIN reserved USING (sku_code)
       ORDER BY sku_code
      """;

    private static final String COMMITTABLE_IN_FACILITY = COMMITTABLE.formatted("", "");
    private static final String COMMITTABLE_BY_SKU =
            COMMITTABLE.formatted("AND sku_code IN (:skuCodes)", "AND move.sku_code IN (:skuCodes)");

    private final JdbcClient jdbcClient;

    public CommittableStockStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Map<String, Integer> lockAndFind(
            UUID ownerId, UUID facilityId, Collection<String> skuCodes, LocalDate today) {
        if (ownerId == null || facilityId == null || skuCodes == null || skuCodes.isEmpty() || today == null) {
            throw new IllegalArgumentException("Committable stock requires owner, facility, SKUs and date");
        }
        Set<String> requested = Set.copyOf(skuCodes);
        jdbcClient
                .sql(LOCK)
                .param("ownerId", ownerId)
                .param("facilityId", facilityId)
                .param("skuCodes", requested)
                .query(UUID.class)
                .list();
        // 另開一個查詢：等到鎖之後，才看得到前一個交易剛保留的數量。
        Map<String, Integer> quantities = new LinkedHashMap<>();
        requested.forEach(skuCode -> quantities.put(skuCode, 0));
        jdbcClient
                .sql(COMMITTABLE_BY_SKU)
                .param("ownerId", ownerId)
                .param("facilityId", facilityId)
                .param("skuCodes", requested)
                .param("today", today)
                .query(CommittableStockStoreAdapter::view)
                .list()
                .forEach(view -> quantities.put(view.skuCode(), view.committableQuantity()));
        return quantities;
    }

    @Override
    public void lockSameSkuInFacility(UUID stockQuantId) {
        jdbcClient
                .sql(LOCK_SAME_SKU)
                .param("stockQuantId", stockQuantId)
                .query(UUID.class)
                .list();
    }

    @Override
    public List<CommittableStockView> findInFacility(UUID ownerId, UUID facilityId, LocalDate today) {
        return List.copyOf(jdbcClient
                .sql(COMMITTABLE_IN_FACILITY)
                .param("ownerId", ownerId)
                .param("facilityId", facilityId)
                .param("today", today)
                .query(CommittableStockStoreAdapter::view)
                .list());
    }

    private static CommittableStockView view(java.sql.ResultSet row, int rowNumber) throws java.sql.SQLException {
        return new CommittableStockView(
                row.getString("sku_code"),
                Math.toIntExact(row.getLong("reserved_quantity")),
                Math.toIntExact(row.getLong("committable_quantity")));
    }
}

package com.flowzati.archone.inventory.movement.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.inventory.movement.application.result.CommittableStockView;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import com.flowzati.archone.inventory.movement.domain.valueobject.CommittableStock;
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
      SELECT sku_code, 'UNASSIGNED' AS kind, expiry_date, SUM(on_hand_quantity - reserved_quantity) AS quantity
        FROM allocatable_stock_quants
       WHERE owner_id = :ownerId
         AND facility_id = :facilityId
         AND (expiry_date IS NULL OR expiry_date >= :today)
         %1$s
       GROUP BY sku_code, expiry_date
      UNION ALL
      -- 揀貨時缺、在等補貨的數量也算已經答應：補到的貨先給它們，不能答應給新的訂單。
      SELECT move.sku_code,
             CASE WHEN shortage.move_id IS NULL THEN 'PROMISED' ELSE 'WAITING_SHORTAGE' END,
             earliest_acceptable_expiry(move.min_expiry_date, move.min_remaining_days, :today),
             SUM(COALESCE(shortage.quantity, move.demand_quantity))
        FROM stock_moves move
        JOIN stock_operations operation ON operation.id = move.stock_operation_id
        JOIN stock_operation_types operation_type ON operation_type.id = operation.stock_operation_type_id
        LEFT JOIN stock_pick_shortages shortage ON shortage.move_id = move.id AND shortage.status = 'WAITING'
       WHERE move.owner_id = :ownerId
         AND (move.state = 'RESERVED' OR shortage.move_id IS NOT NULL)
         AND operation_type.facility_id = :facilityId
         %2$s
       GROUP BY 1, 2, 3
       ORDER BY 1
      """;

    private static final String COMMITTABLE_IN_FACILITY = COMMITTABLE.formatted("", "");
    private static final String COMMITTABLE_BY_SKU =
            COMMITTABLE.formatted("AND sku_code IN (:skuCodes)", "AND move.sku_code IN (:skuCodes)");

    private final JdbcClient jdbcClient;

    public CommittableStockStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Map<String, CommittableStock> lockAndFind(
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
        Map<String, CommittableStock> stocks = find(COMMITTABLE_BY_SKU, ownerId, facilityId, requested, today);
        requested.forEach(skuCode -> stocks.putIfAbsent(skuCode, CommittableStock.none(today)));
        return stocks;
    }

    @Override
    public Map<String, CommittableStock> findAll(UUID ownerId, UUID facilityId, LocalDate today) {
        return find(COMMITTABLE_IN_FACILITY, ownerId, facilityId, Set.of(), today);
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
        return findAll(ownerId, facilityId, today).entrySet().stream()
                .map(stock -> new CommittableStockView(
                        stock.getKey(),
                        stock.getValue().promisedQuantity(),
                        stock.getValue().quantityFor(today)))
                .toList();
    }

    private Map<String, CommittableStock> find(
            String sql, UUID ownerId, UUID facilityId, Set<String> skuCodes, LocalDate today) {
        JdbcClient.StatementSpec statement = jdbcClient
                .sql(sql)
                .param("ownerId", ownerId)
                .param("facilityId", facilityId)
                .param("today", today);
        if (!skuCodes.isEmpty()) {
            statement = statement.param("skuCodes", skuCodes);
        }
        Map<String, CommittableStock> stocks = new LinkedHashMap<>();
        statement.query(row -> {
            LocalDate expiryDate = row.getObject("expiry_date", LocalDate.class);
            int quantity = Math.toIntExact(row.getLong("quantity"));
            CommittableStock stock = stocks.getOrDefault(row.getString("sku_code"), CommittableStock.none(today));
            stocks.put(
                    row.getString("sku_code"),
                    switch (row.getString("kind")) {
                        case "UNASSIGNED" -> stock.withUnassigned(expiryDate, quantity);
                        case "PROMISED" -> stock.withPromised(expiryDate, quantity);
                        case "WAITING_SHORTAGE" -> stock.withWaitingShortage(expiryDate, quantity);
                        default -> throw new IllegalStateException("Unknown stock kind: " + row.getString("kind"));
                    });
        });
        return stocks;
    }
}

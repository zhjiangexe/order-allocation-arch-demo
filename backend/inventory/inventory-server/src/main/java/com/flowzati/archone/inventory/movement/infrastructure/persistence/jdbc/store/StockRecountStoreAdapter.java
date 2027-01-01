package com.flowzati.archone.inventory.movement.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.movement.application.result.OpenRecount;
import com.flowzati.archone.inventory.movement.application.result.RecountProduct;
import com.flowzati.archone.inventory.movement.application.result.ShelfStock;
import com.flowzati.archone.inventory.movement.application.result.StockRecountView;
import com.flowzati.archone.inventory.movement.application.store.StockRecountStore;
import com.flowzati.archone.inventory.movement.domain.enums.RecountCause;
import com.flowzati.archone.inventory.movement.domain.enums.StockCountStatus;
import com.flowzati.archone.inventory.movement.domain.valueobject.RecountReport;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockCount;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockCountLine;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.SequencedMap;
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

    private static final String FIND_OPEN_AT = """
      SELECT id
        FROM stock_recounts
       WHERE owner_id = :ownerId
         AND location_id = :locationId
         AND sku_code = :skuCode
         AND closed_at IS NULL
      """;

    private static final String INSERT_REPORT = """
      INSERT INTO stock_recount_reports (id, recount_id, cause, quantity, reason, reported_at, reported_by)
      VALUES (:id, :recountId, :cause, CAST(:quantity AS INTEGER), CAST(:reason AS VARCHAR), :reportedAt,
              CAST(:reportedBy AS UUID))
      """;

    private static final String FIND_OPEN = """
      SELECT recount.id, recount.owner_id, location.facility_id, recount.location_id, recount.sku_code
        FROM stock_recounts recount
        JOIN stock_locations location ON location.id = recount.location_id
       WHERE recount.id = :recountId
         AND recount.closed_at IS NULL
      """;

    private static final String AWAITING = """
      SELECT EXISTS (
        SELECT 1
          FROM stock_recounts recount
          JOIN stock_counts stock_count ON stock_count.recount_id = recount.id
         WHERE recount.owner_id = :ownerId
           AND recount.location_id = :locationId
           AND recount.sku_code = :skuCode
           AND recount.closed_at IS NULL
           AND stock_count.status = 'AWAITING_CONFIRMATION')
      """;

    private static final String SAVE_COUNT = """
      INSERT INTO stock_counts (id, recount_id, status, confirmation_required, note, counted_at, counted_by,
                                decided_at, decided_by, rejection_reason)
      VALUES (:id, :recountId, :status, :confirmationRequired, CAST(:note AS VARCHAR), :countedAt,
              CAST(:countedBy AS UUID), CAST(:decidedAt AS TIMESTAMPTZ), CAST(:decidedBy AS UUID),
              CAST(:rejectionReason AS VARCHAR))
          ON CONFLICT (id) DO UPDATE
         SET status = EXCLUDED.status,
             decided_at = EXCLUDED.decided_at,
             decided_by = EXCLUDED.decided_by,
             rejection_reason = EXCLUDED.rejection_reason
      """;

    private static final String INSERT_COUNT_LINE = """
      INSERT INTO stock_count_lines (count_id, expiry_date, shelf_quantity, good_quantity, damaged_quantity)
      VALUES (:countId, CAST(:expiryDate AS DATE), :shelfQuantity, :goodQuantity, :damagedQuantity)
          ON CONFLICT (count_id, expiry_date) DO NOTHING
      """;

    private static final String SUM_SELF_CONFIRMED = """
      SELECT COALESCE(SUM(ABS(line.good_quantity - line.shelf_quantity)), 0)
        FROM stock_counts stock_count
        JOIN stock_count_lines line ON line.count_id = stock_count.id
       WHERE stock_count.counted_by = :userId
         AND stock_count.counted_at > :since
         AND NOT stock_count.confirmation_required
      """;

    private static final String FIND_PRODUCT = """
      SELECT has_expiry_date, recount_difference_limit
        FROM recount_product_sources
       WHERE owner_id = :ownerId
         AND sku_code = :skuCode
      """;

    /** 帳上數量扣掉兩種已經不在架上的貨：揀走還沒出貨的，以及取消後還沒放回的。 */
    private static final String SHELF_STOCK = """
      WITH quant AS (
        SELECT id, expiry_date, on_hand_quantity
          FROM stock_quants
         WHERE owner_id = :ownerId
           AND location_id = :locationId
           AND sku_code = :skuCode
      ), movement AS (
        SELECT expiry_date, on_hand_quantity AS quantity
          FROM quant
         UNION ALL
        SELECT picked.expiry_date, -picked.picked_quantity
          FROM picked_stock_sources picked
          JOIN stock_moves move ON move.id = picked.move_id
         WHERE picked.location_id = :locationId
           AND move.owner_id = :ownerId
           AND move.sku_code = :skuCode
           AND move.state = 'ASSIGNED'
         UNION ALL
        SELECT quant.expiry_date, hold.put_back_quantity + hold.unreturned_quantity - hold.held_quantity
          FROM stock_putback_holds hold
          JOIN quant ON quant.id = hold.stock_quant_id
      )
      SELECT expiry_date, SUM(quantity) AS quantity
        FROM movement
       GROUP BY expiry_date
       ORDER BY expiry_date
      """;

    private static final String FIND_IN_FACILITY = """
      SELECT recount.id, recount.owner_id, recount.location_id, recount.sku_code, recount.opened_at, recount.closed_at
        FROM stock_recounts recount
        JOIN stock_locations location ON location.id = recount.location_id
       WHERE location.facility_id = :facilityId
         AND (:unrestricted OR recount.owner_id IN (:ownerIds))
         AND recount.closed_at IS %s
      """;

    private static final String FIND_ALL_OPEN =
            FIND_IN_FACILITY.formatted("NULL") + " ORDER BY recount.opened_at, recount.id";
    private static final String FIND_RECENTLY_CLOSED =
            FIND_IN_FACILITY.formatted("NOT NULL") + " ORDER BY recount.closed_at DESC, recount.id LIMIT :limit";

    private static final String FIND_REPORTS = """
      SELECT id, cause, quantity, reason, reported_at, reported_by
        FROM stock_recount_reports
       WHERE recount_id = :recountId
       ORDER BY reported_at, id
      """;

    private static final String SELECT_COUNT = """
      SELECT id, recount_id, status, confirmation_required, note, counted_at, counted_by, decided_at, decided_by,
             rejection_reason
        FROM stock_counts
      """;

    private static final String FIND_COUNT_LINES = """
      SELECT expiry_date, shelf_quantity, good_quantity, damaged_quantity
        FROM stock_count_lines
       WHERE count_id = :countId
       ORDER BY expiry_date
      """;

    private final JdbcClient jdbcClient;

    public StockRecountStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID open(UUID ownerId, UUID locationId, String skuCode, RecountReport report) {
        Optional<UUID> alreadyReported = jdbcClient
                .sql("SELECT recount_id FROM stock_recount_reports WHERE id = :id")
                .param("id", report.id())
                .query(UUID.class)
                .optional();
        if (alreadyReported.isPresent()) {
            return alreadyReported.orElseThrow();
        }
        jdbcClient
                .sql(INSERT)
                .param("id", IdGenerator.nextId())
                .param("ownerId", ownerId)
                .param("locationId", locationId)
                .param("skuCode", skuCode)
                .param("openedAt", Timestamp.from(report.reportedAt()))
                .update();
        UUID recountId = jdbcClient
                .sql(FIND_OPEN_AT)
                .param("ownerId", ownerId)
                .param("locationId", locationId)
                .param("skuCode", skuCode)
                .query(UUID.class)
                .single();
        jdbcClient
                .sql(INSERT_REPORT)
                .param("id", report.id())
                .param("recountId", recountId)
                .param("cause", report.cause().name())
                .param("quantity", report.quantity())
                .param("reason", report.reason())
                .param("reportedAt", Timestamp.from(report.reportedAt()))
                .param("reportedBy", report.reportedBy())
                .update();
        return recountId;
    }

    @Override
    public Optional<OpenRecount> findOpen(UUID recountId) {
        return jdbcClient
                .sql(FIND_OPEN)
                .param("recountId", recountId)
                .query((row, rowNumber) -> new OpenRecount(
                        row.getObject("id", UUID.class),
                        row.getObject("owner_id", UUID.class),
                        row.getObject("facility_id", UUID.class),
                        row.getObject("location_id", UUID.class),
                        row.getString("sku_code")))
                .optional();
    }

    @Override
    public boolean isAwaitingConfirmation(UUID ownerId, UUID locationId, String skuCode) {
        return jdbcClient
                .sql(AWAITING)
                .param("ownerId", ownerId)
                .param("locationId", locationId)
                .param("skuCode", skuCode)
                .query(Boolean.class)
                .single();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void close(UUID recountId, Instant closedAt) {
        int closed = jdbcClient
                .sql("UPDATE stock_recounts SET closed_at = :closedAt WHERE id = :id AND closed_at IS NULL")
                .param("closedAt", Timestamp.from(closedAt))
                .param("id", recountId)
                .update();
        if (closed != 1) {
            throw new IllegalStateException("Stock recount is no longer open: " + recountId);
        }
    }

    @Override
    public Optional<StockCount> findCount(UUID countId) {
        return jdbcClient
                .sql(SELECT_COUNT + " WHERE id = :id")
                .param("id", countId)
                .query((row, rowNumber) -> toCount(row))
                .optional();
    }

    @Override
    public Optional<StockCount> findAwaiting(UUID recountId) {
        return jdbcClient
                .sql(SELECT_COUNT + " WHERE recount_id = :recountId AND status = 'AWAITING_CONFIRMATION'")
                .param("recountId", recountId)
                .query((row, rowNumber) -> toCount(row))
                .optional();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void saveCount(StockCount count) {
        jdbcClient
                .sql(SAVE_COUNT)
                .param("id", count.countId())
                .param("recountId", count.recountId())
                .param("status", count.status().name())
                .param("confirmationRequired", count.confirmationRequired())
                .param("note", count.note())
                .param("countedAt", Timestamp.from(count.countedAt()))
                .param("countedBy", count.countedBy())
                .param("decidedAt", count.decidedAt() == null ? null : Timestamp.from(count.decidedAt()))
                .param("decidedBy", count.decidedBy())
                .param("rejectionReason", count.rejectionReason())
                .update();
        for (StockCountLine line : count.lines()) {
            jdbcClient
                    .sql(INSERT_COUNT_LINE)
                    .param("countId", count.countId())
                    .param("expiryDate", line.expiryDate())
                    .param("shelfQuantity", line.shelfQuantity())
                    .param("goodQuantity", line.goodQuantity())
                    .param("damagedQuantity", line.damagedQuantity())
                    .update();
        }
    }

    @Override
    public int sumSelfConfirmedDifference(UUID userId, Instant since) {
        return jdbcClient
                .sql(SUM_SELF_CONFIRMED)
                .param("userId", userId)
                .param("since", Timestamp.from(since))
                .query(Integer.class)
                .single();
    }

    @Override
    public RecountProduct findProduct(UUID ownerId, String skuCode) {
        return jdbcClient
                .sql(FIND_PRODUCT)
                .param("ownerId", ownerId)
                .param("skuCode", skuCode)
                .query((row, rowNumber) -> new RecountProduct(
                        row.getBoolean("has_expiry_date"), row.getObject("recount_difference_limit", Integer.class)))
                .single();
    }

    @Override
    public ShelfStock findShelfStock(UUID ownerId, UUID locationId, String skuCode) {
        SequencedMap<LocalDate, Integer> quantities = new LinkedHashMap<>();
        jdbcClient
                .sql(SHELF_STOCK)
                .param("ownerId", ownerId)
                .param("locationId", locationId)
                .param("skuCode", skuCode)
                .query(row -> {
                    quantities.put(row.getObject("expiry_date", LocalDate.class), row.getInt("quantity"));
                });
        return new ShelfStock(quantities);
    }

    @Override
    public List<StockRecountView> findInFacility(AccessibleOwners owners, UUID facilityId, int closedLimit) {
        if (!owners.unrestricted() && owners.ownerIds().isEmpty()) {
            return List.of();
        }
        List<StockRecountView> views = new ArrayList<>(inFacility(FIND_ALL_OPEN, owners, facilityId)
                .query(this::toView)
                .list());
        views.addAll(inFacility(FIND_RECENTLY_CLOSED, owners, facilityId)
                .param("limit", closedLimit)
                .query(this::toView)
                .list());
        return List.copyOf(views);
    }

    private JdbcClient.StatementSpec inFacility(String sql, AccessibleOwners owners, UUID facilityId) {
        return jdbcClient
                .sql(sql)
                .param("facilityId", facilityId)
                .param("unrestricted", owners.unrestricted())
                // IN 不能是空清單；不限貨主時不會用到。
                .param("ownerIds", owners.unrestricted() ? List.of(facilityId) : owners.ownerIds());
    }

    private StockRecountView toView(ResultSet row, int rowNumber) throws SQLException {
        UUID recountId = row.getObject("id", UUID.class);
        UUID ownerId = row.getObject("owner_id", UUID.class);
        UUID locationId = row.getObject("location_id", UUID.class);
        String skuCode = row.getString("sku_code");
        ShelfStock shelf = findShelfStock(ownerId, locationId, skuCode);
        return new StockRecountView(
                recountId,
                ownerId,
                locationId,
                skuCode,
                row.getTimestamp("opened_at").toInstant(),
                instant(row, "closed_at"),
                shelf.expiryDates(),
                shelf.version(),
                findReports(recountId),
                jdbcClient
                        .sql(SELECT_COUNT + " WHERE recount_id = :recountId ORDER BY counted_at DESC, id DESC")
                        .param("recountId", recountId)
                        .query((count, countNumber) -> toCount(count))
                        .list());
    }

    private List<RecountReport> findReports(UUID recountId) {
        return jdbcClient
                .sql(FIND_REPORTS)
                .param("recountId", recountId)
                .query((row, rowNumber) -> new RecountReport(
                        row.getObject("id", UUID.class),
                        RecountCause.valueOf(row.getString("cause")),
                        row.getObject("quantity", Integer.class),
                        row.getString("reason"),
                        row.getTimestamp("reported_at").toInstant(),
                        row.getObject("reported_by", UUID.class)))
                .list();
    }

    private StockCount toCount(ResultSet row) throws SQLException {
        UUID countId = row.getObject("id", UUID.class);
        return new StockCount(
                countId,
                row.getObject("recount_id", UUID.class),
                StockCountStatus.valueOf(row.getString("status")),
                row.getBoolean("confirmation_required"),
                findCountLines(countId),
                row.getString("note"),
                row.getTimestamp("counted_at").toInstant(),
                row.getObject("counted_by", UUID.class),
                instant(row, "decided_at"),
                row.getObject("decided_by", UUID.class),
                row.getString("rejection_reason"));
    }

    private List<StockCountLine> findCountLines(UUID countId) {
        return jdbcClient
                .sql(FIND_COUNT_LINES)
                .param("countId", countId)
                .query((row, rowNumber) -> new StockCountLine(
                        row.getObject("expiry_date", LocalDate.class),
                        row.getInt("shelf_quantity"),
                        row.getInt("good_quantity"),
                        row.getInt("damaged_quantity")))
                .list();
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        Timestamp timestamp = row.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }
}

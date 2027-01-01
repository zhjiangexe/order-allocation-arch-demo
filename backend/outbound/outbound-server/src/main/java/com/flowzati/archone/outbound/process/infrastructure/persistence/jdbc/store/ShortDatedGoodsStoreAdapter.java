package com.flowzati.archone.outbound.process.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.process.application.result.ShortDatedGoods;
import com.flowzati.archone.outbound.process.application.result.ShortDatedShipment;
import com.flowzati.archone.outbound.process.application.store.ShortDatedGoodsStore;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ShortDatedGoodsStoreAdapter implements ShortDatedGoodsStore {

    /** 同一張單有兩行要同一種商品時，以要求比較嚴的那一行為準。 */
    private static final String AWAITING_OWNER = """
      SELECT shipment.id, shipment.order_id, shipment.external_order_no, shipment.facility_id, shipment.status,
             shipment.dispatch_by, task.sku_code, task.expiry_date, sum(task.picked_quantity) AS quantity,
             CAST(:today AS DATE) + max(line.min_remaining_days) AS required_expiry_date
        FROM outbound_shipments shipment
        JOIN outbound_picking_works work ON work.shipment_id = shipment.id
        JOIN outbound_pick_tasks task ON task.work_id = work.id
        JOIN outbound_shipment_lines line ON line.move_id = task.move_id
       WHERE %s
         AND shipment.status IN ('PICKING', 'PICKED', 'PACKING', 'PACKED', 'STAGED')
         AND task.picked_quantity > 0
         AND task.expiry_date >= :today
         AND task.expiry_date < CAST(:today AS DATE) + line.min_remaining_days
         AND NOT EXISTS (
               SELECT 1 FROM outbound_short_dated_acceptances acceptance
                WHERE acceptance.shipment_id = shipment.id
                  AND acceptance.sku_code = task.sku_code
                  AND acceptance.expiry_date = task.expiry_date)
       GROUP BY shipment.id, task.sku_code, task.expiry_date
       ORDER BY shipment.dispatch_by, shipment.id, task.sku_code, task.expiry_date
      """;

    private static final String OF_SHIPMENT = AWAITING_OWNER.formatted("shipment.id = :shipmentId");
    private static final String OF_OWNER = AWAITING_OWNER.formatted("shipment.owner_id = :ownerId");

    private static final String UNSTARTED = """
      SELECT shipment.id
        FROM outbound_shipments shipment
        JOIN outbound_picking_works work ON work.shipment_id = shipment.id
       WHERE shipment.status = 'RELEASED'
         AND work.status = 'OPEN'
         AND EXISTS (
               SELECT 1
                 FROM outbound_pick_tasks task
                 JOIN outbound_shipment_lines line ON line.move_id = task.move_id
                WHERE task.work_id = work.id
                  AND task.expiry_date < CAST(:today AS DATE) + COALESCE(line.min_remaining_days, 0))
       ORDER BY shipment.dispatch_by, shipment.id
       LIMIT :limit
      """;

    private static final String INSERT_ACCEPTANCE = """
      INSERT INTO outbound_short_dated_acceptances
             (shipment_id, sku_code, expiry_date, quantity, required_expiry_date, accepted_at, accepted_by)
      VALUES (:shipmentId, :skuCode, :expiryDate, :quantity, :requiredExpiryDate, :acceptedAt,
              CAST(:acceptedBy AS UUID))
      """;

    private final JdbcClient jdbcClient;

    public ShortDatedGoodsStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public List<ShortDatedGoods> findAwaitingOwner(UUID shipmentId, LocalDate today) {
        return jdbcClient
                .sql(OF_SHIPMENT)
                .param("shipmentId", shipmentId)
                .param("today", today)
                .query((row, ignored) -> toGoods(row))
                .list();
    }

    @Override
    public List<ShortDatedShipment> findShipmentsAwaitingOwner(UUID ownerId, LocalDate today) {
        Map<UUID, ShortDatedShipment> shipments = new LinkedHashMap<>();
        jdbcClient.sql(OF_OWNER).param("ownerId", ownerId).param("today", today).query(row -> {
            ShortDatedShipment shipment = toShipment(row);
            shipments.merge(shipment.shipmentId(), shipment, ShortDatedGoodsStoreAdapter::withGoodsOf);
        });
        return List.copyOf(shipments.values());
    }

    @Override
    public List<UUID> findUnstartedShipments(LocalDate today, int limit) {
        return jdbcClient
                .sql(UNSTARTED)
                .param("today", today)
                .param("limit", limit)
                .query(UUID.class)
                .list();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void saveAcceptance(UUID shipmentId, List<ShortDatedGoods> goods, UUID acceptedBy, Instant acceptedAt) {
        for (ShortDatedGoods accepted : goods) {
            jdbcClient
                    .sql(INSERT_ACCEPTANCE)
                    .param("shipmentId", shipmentId)
                    .param("skuCode", accepted.skuCode())
                    .param("expiryDate", accepted.expiryDate())
                    .param("quantity", accepted.quantity())
                    .param("requiredExpiryDate", accepted.requiredExpiryDate())
                    .param("acceptedAt", Timestamp.from(acceptedAt))
                    .param("acceptedBy", acceptedBy)
                    .update();
        }
    }

    private static ShortDatedShipment toShipment(ResultSet row) throws SQLException {
        return new ShortDatedShipment(
                row.getObject("id", UUID.class),
                row.getObject("order_id", UUID.class),
                row.getString("external_order_no"),
                row.getObject("facility_id", UUID.class),
                ShipmentStatus.valueOf(row.getString("status")),
                row.getTimestamp("dispatch_by").toInstant(),
                List.of(toGoods(row)));
    }

    private static ShortDatedShipment withGoodsOf(ShortDatedShipment shipment, ShortDatedShipment other) {
        List<ShortDatedGoods> goods = new ArrayList<>(shipment.goods());
        goods.addAll(other.goods());
        return new ShortDatedShipment(
                shipment.shipmentId(),
                shipment.orderId(),
                shipment.externalOrderNo(),
                shipment.facilityId(),
                shipment.status(),
                shipment.dispatchBy(),
                goods);
    }

    private static ShortDatedGoods toGoods(ResultSet row) throws SQLException {
        return new ShortDatedGoods(
                row.getString("sku_code"),
                row.getInt("quantity"),
                row.getObject("expiry_date", LocalDate.class),
                row.getObject("required_expiry_date", LocalDate.class));
    }
}

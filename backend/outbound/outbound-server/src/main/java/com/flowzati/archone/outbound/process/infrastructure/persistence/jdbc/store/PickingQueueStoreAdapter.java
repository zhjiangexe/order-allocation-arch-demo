package com.flowzati.archone.outbound.process.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.outbound.process.application.store.PickingQueueStore;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PickingQueueStoreAdapter implements PickingQueueStore {

    private static final String SERIALIZE_CLAIMS =
            "SELECT pg_advisory_xact_lock(hashtextextended('outbound-picker:' || :pickerId, 0))";

    private static final String UNFINISHED_OF_PICKER = """
      SELECT work.id
        FROM outbound_picking_works work
       WHERE work.picker_id = :pickerId
         AND work.status = 'IN_PROGRESS'
      """;

    private static final String UNFINISHED_WITHOUT_PICKER = """
      SELECT work.id
        FROM outbound_picking_works work
        JOIN outbound_shipments shipment ON shipment.id = work.shipment_id
       WHERE work.picker_id IS NULL
         AND work.status = 'IN_PROGRESS'
         AND shipment.facility_id = :facilityId
       ORDER BY work.started_at, work.id
       LIMIT 1
      """;

    /** 有任務因取消而沒揀，才是揀到一半被取消；揀完才取消的貨已經交給包裝。 */
    private static final String STOPPED = """
      SELECT work.id
        FROM outbound_picking_works work
        JOIN outbound_shipments shipment ON shipment.id = work.shipment_id
       WHERE work.picker_id IS NOT DISTINCT FROM CAST(:pickerId AS UUID)
         AND work.status = 'CANCELLED'
         AND shipment.status = 'CANCELLING'
         AND shipment.facility_id = :facilityId
         AND EXISTS (
               SELECT 1 FROM outbound_pick_tasks task WHERE task.work_id = work.id AND task.status = 'CANCELLED')
       ORDER BY work.started_at DESC, work.id DESC
       LIMIT 1
      """;

    /** 排序與 ShipmentQueueViewStoreAdapter 相同：畫面最上面那一張就是下一張被領走的。 */
    private static final String LOCK_NEXT = """
      SELECT work.id
        FROM outbound_picking_works work
        JOIN outbound_shipments shipment ON shipment.id = work.shipment_id
       WHERE shipment.facility_id = :facilityId
         AND ((shipment.status = 'RELEASED' AND work.status = 'OPEN')
              -- 缺貨停下來的單，補到貨以後才有待揀的任務。
              OR (shipment.status = 'PICKING' AND work.status = 'PAUSED' AND EXISTS (
                    SELECT 1 FROM outbound_pick_tasks task WHERE task.work_id = work.id AND task.status = 'PENDING')))
         %s
       ORDER BY shipment.expedited_at ASC NULLS LAST, shipment.release_priority DESC, shipment.dispatch_by,
                shipment.created_at, shipment.id
       LIMIT 1
         FOR UPDATE OF work SKIP LOCKED
      """;

    private static final String LOCK_NEXT_OF_ALL_OWNERS = LOCK_NEXT.formatted("");
    private static final String LOCK_NEXT_OF_OWNERS = LOCK_NEXT.formatted("AND shipment.owner_id IN (:ownerIds)");

    private final JdbcClient jdbcClient;

    public PickingQueueStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void serializeClaimsOf(UUID pickerId) {
        if (pickerId == null) {
            return;
        }
        jdbcClient
                .sql(SERIALIZE_CLAIMS)
                .param("pickerId", pickerId.toString())
                .query((row, ignored) -> 0)
                .single();
    }

    @Override
    public Optional<UUID> findUnfinishedWorkId(UUID pickerId, UUID facilityId) {
        if (pickerId == null) {
            return jdbcClient
                    .sql(UNFINISHED_WITHOUT_PICKER)
                    .param("facilityId", facilityId)
                    .query(UUID.class)
                    .optional();
        }
        return jdbcClient
                .sql(UNFINISHED_OF_PICKER)
                .param("pickerId", pickerId)
                .query(UUID.class)
                .optional();
    }

    @Override
    public Optional<UUID> findStoppedWorkId(UUID pickerId, UUID facilityId) {
        return jdbcClient
                .sql(STOPPED)
                .param("pickerId", pickerId)
                .param("facilityId", facilityId)
                .query(UUID.class)
                .optional();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<UUID> lockNextAvailableWorkId(UUID facilityId, AccessibleOwners owners) {
        if (owners.unrestricted()) {
            return jdbcClient
                    .sql(LOCK_NEXT_OF_ALL_OWNERS)
                    .param("facilityId", facilityId)
                    .query(UUID.class)
                    .optional();
        }
        if (owners.ownerIds().isEmpty()) {
            return Optional.empty();
        }
        return jdbcClient
                .sql(LOCK_NEXT_OF_OWNERS)
                .param("facilityId", facilityId)
                .param("ownerIds", owners.ownerIds())
                .query(UUID.class)
                .optional();
    }
}

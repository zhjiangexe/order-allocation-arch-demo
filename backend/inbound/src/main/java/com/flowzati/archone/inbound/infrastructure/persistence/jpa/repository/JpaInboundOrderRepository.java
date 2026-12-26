package com.flowzati.archone.inbound.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.inbound.domain.enums.PutawayStatus;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.model.InboundOrderEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaInboundOrderRepository extends JpaRepository<InboundOrderEntity, UUID> {

    /** {@code filter} 是 {@code InboundOrderFilter} 的名稱；清單與數量共用，兩者才不會對不上。 */
    String MATCHES = """
            where (:unrestricted = true or inboundOrder.ownerId in :ownerIds)
              and locate(lower(:externalOrderNo), lower(inboundOrder.externalOrderNo)) > 0
              and (:filter is null
                or (:filter = 'UNFINISHED'
                  and inboundOrder.status not in (COMPLETED, CLOSED_WITHOUT_STOCK, CANCELLED))
                or (:filter = 'DUE'
                  and inboundOrder.status = AWAITING_ARRIVAL and inboundOrder.expectedArrivalDate <= :today)
                or (:filter = 'AWAITING_INSPECTION' and exists (
                  select 1 from inboundOrder.arrivals arrival where arrival.status = AWAITING_INSPECTION))
                or (:filter = 'AWAITING_PUTAWAY' and exists (
                  select 1 from inboundOrder.arrivals arrival
                  where arrival.status in (AWAITING_PUTAWAY, PUTTING_AWAY)))
                or (:filter = 'NEEDS_ATTENTION' and exists (
                  select 1 from inboundOrder.arrivals arrival join arrival.putaways putaway
                  where putaway.status = NEEDS_ATTENTION))
                or (:filter = 'FINISHED'
                  and inboundOrder.status in (COMPLETED, CLOSED_WITHOUT_STOCK, CANCELLED)))
            """;

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select inboundOrder from InboundOrderEntity inboundOrder where inboundOrder.id = :id")
    Optional<InboundOrderEntity> findLockedById(@Param("id") UUID id);

    @Query("select count(arrival) > 0 from ArrivalEntity arrival where arrival.id = :id")
    boolean existsArrival(@Param("id") UUID id);

    @Query("select count(putaway) > 0 from PutawayEntity putaway where putaway.id = :id")
    boolean existsPutaway(@Param("id") UUID id);

    @Query("""
            select inboundOrder.id from InboundOrderEntity inboundOrder
            join inboundOrder.arrivals arrival
            join arrival.putaways putaway
            where putaway.id = :id
            """)
    Optional<UUID> findIdByPutawayId(@Param("id") UUID id);

    @Query("""
            select putaway.id from PutawayEntity putaway
            where putaway.status = :status and putaway.stockUpdateStartedAt <= :startedAtOrBefore
            order by putaway.stockUpdateStartedAt, putaway.id
            """)
    List<UUID> findPutawayIds(
            @Param("status") PutawayStatus status, @Param("startedAtOrBefore") Instant startedAtOrBefore);

    boolean existsByOwnerIdAndExternalOrderNo(UUID ownerId, String externalOrderNo);

    @Query("select inboundOrder from InboundOrderEntity inboundOrder " + MATCHES)
    List<InboundOrderEntity> findMatching(
            @Param("unrestricted") boolean unrestricted,
            @Param("ownerIds") Set<UUID> ownerIds,
            @Param("externalOrderNo") String externalOrderNo,
            @Param("filter") String filter,
            @Param("today") LocalDate today,
            Sort sort,
            Limit limit);

    @Query("select count(inboundOrder) from InboundOrderEntity inboundOrder " + MATCHES)
    long countMatching(
            @Param("unrestricted") boolean unrestricted,
            @Param("ownerIds") Set<UUID> ownerIds,
            @Param("externalOrderNo") String externalOrderNo,
            @Param("filter") String filter,
            @Param("today") LocalDate today);
}

package com.flowzati.archone.inbound.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.inbound.domain.enums.PutawayStatus;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.model.InboundOrderEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaInboundOrderRepository extends JpaRepository<InboundOrderEntity, UUID> {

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

    @Query("""
            select inboundOrder from InboundOrderEntity inboundOrder
            where (:unrestricted = true or inboundOrder.ownerId in :ownerIds)
              and (:externalOrderNo is null or inboundOrder.externalOrderNo = :externalOrderNo)
            order by inboundOrder.createdAt desc, inboundOrder.id desc
            """)
    List<InboundOrderEntity> findRecent(
            @Param("unrestricted") boolean unrestricted,
            @Param("ownerIds") Set<UUID> ownerIds,
            @Param("externalOrderNo") String externalOrderNo,
            Limit limit);
}

package com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.outbound.packing.domain.enums.CartonStatus;
import com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.model.CartonEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaCartonRepository extends JpaRepository<CartonEntity, UUID> {

    @Query("select distinct carton from CartonEntity carton left join fetch carton.lines "
            + "where carton.shipmentId = :shipmentId order by carton.cartonNo asc")
    List<CartonEntity> findWithLinesByShipmentId(@Param("shipmentId") UUID shipmentId);

    @Query("select carton.shipmentId from CartonEntity carton where carton.cartonNo = :cartonNo")
    Optional<UUID> findShipmentIdByCartonNo(@Param("cartonNo") String cartonNo);

    boolean existsByShipmentIdAndPackRequestId(UUID shipmentId, UUID packRequestId);

    @Query("select count(carton) > 0 from CartonEntity carton "
            + "where carton.carrierId = :carrierId and carton.trackingNo = :trackingNo "
            + "and carton.shipmentId <> :shipmentId and carton.status = :status")
    boolean existsWithTrackingNoInAnotherShipment(
            @Param("carrierId") UUID carrierId,
            @Param("trackingNo") String trackingNo,
            @Param("shipmentId") UUID shipmentId,
            @Param("status") CartonStatus status);

    @Query("select distinct carton.trackingNo from CartonEntity carton join CartonEntity other "
            + "on other.carrierId = carton.carrierId and other.trackingNo = carton.trackingNo "
            + "and other.shipmentId <> carton.shipmentId and other.status = :status "
            + "where carton.shipmentId = :shipmentId and carton.status = :status")
    List<String> findTrackingNosUsedByOtherShipments(
            @Param("shipmentId") UUID shipmentId, @Param("status") CartonStatus status);

    /** 鎖到交易結束；回傳值沒有意義，只是讓查詢有一個欄位可以讀。 */
    @Query(value = "select cast(pg_advisory_xact_lock(hashtextextended(:lockKey, 0)) as text)", nativeQuery = true)
    String lockUntilTransactionEnds(@Param("lockKey") String lockKey);

    @Query(value = "select nextval('outbound_carton_no_seq') from generate_series(1, :count)", nativeQuery = true)
    List<Long> nextCartonSequenceValues(@Param("count") int count);
}

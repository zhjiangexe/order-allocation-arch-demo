package com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.store;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.outbound.packing.application.enums.PackingApplicationErrorCode;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.packing.domain.enums.CartonStatus;
import com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.mapper.CartonMapper;
import com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.model.CartonEntity;
import com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.repository.JpaCartonRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class CartonStoreAdapter implements CartonStore {

    /** 箱號：CTN 加上十位數的流水號。 */
    private static final String CARTON_NO_FORMAT = "CTN%010d";

    private static final String TRACKING_NO_CONSTRAINT = "ex_outbound_cartons_tracking_no_one_shipment";

    private final JpaCartonRepository repository;

    public CartonStoreAdapter(JpaCartonRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<String> nextCartonNos(int count) {
        if (count <= 0) {
            throw new IllegalArgumentException("Carton number count must be positive");
        }
        return repository.nextCartonSequenceValues(count).stream()
                .map(CARTON_NO_FORMAT::formatted)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Carton> findById(UUID cartonId) {
        return repository.findById(cartonId).map(CartonMapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> findShipmentIdByCartonNo(String cartonNo) {
        return repository.findShipmentIdByCartonNo(cartonNo);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Carton> findByShipmentId(UUID shipmentId) {
        return repository.findWithLinesByShipmentId(shipmentId).stream()
                .map(CartonMapper::toDomain)
                .toList();
    }

    @Override
    public boolean existsByPackRequest(UUID shipmentId, UUID packRequestId) {
        return repository.existsByShipmentIdAndPackRequestId(shipmentId, packRequestId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean claimTrackingNo(UUID carrierId, String trackingNo, UUID shipmentId) {
        repository.lockUntilTransactionEnds("outbound-tracking-no:" + carrierId + ":" + trackingNo);
        return !repository.existsWithTrackingNoInAnotherShipment(
                carrierId, trackingNo, shipmentId, CartonStatus.PACKED);
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> findTrackingNosUsedByOtherShipments(UUID shipmentId) {
        return repository.findTrackingNosUsedByOtherShipments(shipmentId, CartonStatus.PACKED);
    }

    @Override
    @Transactional
    public void saveAll(List<Carton> cartons) {
        Map<UUID, CartonEntity> existing = repository
                .findAllById(cartons.stream().map(Carton::id).toList())
                .stream()
                .collect(Collectors.toMap(CartonEntity::getId, Function.identity()));
        List<CartonEntity> entities = cartons.stream()
                .map(carton -> {
                    CartonEntity entity = existing.get(carton.id());
                    if (entity == null) {
                        return CartonMapper.toEntity(carton);
                    }
                    CartonMapper.updateEntity(entity, carton);
                    return entity;
                })
                .toList();
        // 箱子的紀錄接著由另一條路寫入，箱子必須先寫進資料庫，外鍵才成立。
        try {
            repository.saveAllAndFlush(entities);
        } catch (DataIntegrityViolationException exception) {
            // 事前已經檢查過；這裡是資料被別的途徑改動時的最後一道。
            if (String.valueOf(exception.getMostSpecificCause().getMessage()).contains(TRACKING_NO_CONSTRAINT)) {
                throw new ApplicationConflictException(
                        PackingApplicationErrorCode.TRACKING_NO_USED_BY_ANOTHER_SHIPMENT,
                        "Tracking number is already used by another shipment");
            }
            throw exception;
        }
    }
}

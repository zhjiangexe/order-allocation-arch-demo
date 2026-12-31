package com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.store;

import com.flowzati.archone.logisticsdata.application.store.CarrierStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Carrier;
import com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.mapper.CarrierMapper;
import com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.repository.JpaCarrierRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class CarrierStoreAdapter implements CarrierStore {

    private final JpaCarrierRepository repository;

    public CarrierStoreAdapter(JpaCarrierRepository repository) {
        this.repository = repository;
    }

    @Override
    public void save(Carrier carrier) {
        // 紀錄以 JDBC 寫入並參照這一列，必須先寫進資料庫。
        repository.saveAndFlush(CarrierMapper.toEntity(carrier));
    }

    @Override
    public Optional<Carrier> findById(UUID carrierId) {
        return repository.findById(carrierId).map(CarrierMapper::toDomain);
    }

    @Override
    @Transactional
    public Optional<Carrier> findByIdForUpdate(UUID carrierId) {
        return repository.findLockedById(carrierId).map(CarrierMapper::toDomain);
    }

    @Override
    public Optional<Carrier> findByCode(String code) {
        return repository.findByCode(code).map(CarrierMapper::toDomain);
    }

    @Override
    public List<Carrier> findAll() {
        return repository.findAllByOrderByCodeAsc().stream()
                .map(CarrierMapper::toDomain)
                .toList();
    }
}

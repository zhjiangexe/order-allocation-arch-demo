package com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.store;

import com.flowzati.archone.foundation.error.ApplicationRuleViolationException;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.store.ProductStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Product;
import com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.mapper.ProductMapper;
import com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.repository.JpaProductRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ProductStoreAdapter implements ProductStore {

    /** 是否上架過由資料庫檢查，因為庫存與入庫不屬於這個模組。 */
    private static final String EXPIRY_SETTING_CONSTRAINT = "ck_products_expiry_setting_unused";

    private final JpaProductRepository repository;

    public ProductStoreAdapter(JpaProductRepository repository) {
        this.repository = repository;
    }

    @Override
    public void save(Product product) {
        // 紀錄的編號由資料庫產生，會立刻寫入；商品必須先寫入，外鍵才成立。
        try {
            repository.saveAndFlush(ProductMapper.toEntity(product));
        } catch (DataIntegrityViolationException exception) {
            if (String.valueOf(exception.getMostSpecificCause().getMessage()).contains(EXPIRY_SETTING_CONSTRAINT)) {
                throw new ApplicationRuleViolationException(
                        CatalogErrorCode.EXPIRY_SETTING_IN_USE,
                        "The product has already been put away: " + product.getProductCode());
            }
            throw exception;
        }
    }

    @Override
    public Optional<Product> findByCode(UUID ownerId, String productCode) {
        return repository.findByOwnerIdAndProductCode(ownerId, productCode).map(ProductMapper::toDomain);
    }

    @Override
    @Transactional
    public Optional<Product> findByCodeForUpdate(UUID ownerId, String productCode) {
        return repository
                .findLockedByOwnerIdAndProductCode(ownerId, productCode)
                .map(ProductMapper::toDomain);
    }

    @Override
    public List<Product> findByOwner(UUID ownerId) {
        return repository.findByOwnerIdOrderByProductCodeAsc(ownerId).stream()
                .map(ProductMapper::toDomain)
                .toList();
    }
}

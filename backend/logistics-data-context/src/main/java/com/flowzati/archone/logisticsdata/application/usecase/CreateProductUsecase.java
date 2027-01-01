package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.error.AlreadyExistsException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.invocation.CreateProductCommand;
import com.flowzati.archone.logisticsdata.application.service.SkuCreationService;
import com.flowzati.archone.logisticsdata.application.store.ProductRecordStore;
import com.flowzati.archone.logisticsdata.application.store.ProductStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Product;
import com.flowzati.archone.logisticsdata.domain.valueobject.ProductRecord;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreateProductUsecase {

    private final ProductStore productStore;
    private final ProductRecordStore productRecordStore;
    private final SkuCreationService skuCreationService;
    private final BusinessClock clock;

    public CreateProductUsecase(
            ProductStore productStore,
            ProductRecordStore productRecordStore,
            SkuCreationService skuCreationService,
            BusinessClock clock) {
        this.productStore = productStore;
        this.productRecordStore = productRecordStore;
        this.skuCreationService = skuCreationService;
        this.clock = clock;
    }

    @Transactional
    public Product create(CreateProductCommand command) {
        Instant now = clock.instant();
        Product product = new Product(
                IdGenerator.nextId(),
                command.ownerId(),
                command.productCode(),
                command.name(),
                command.temperatureZone(),
                command.hasExpiryDate(),
                command.recountDifferenceLimit(),
                command.minRemainingDays());
        if (productStore.findByCode(command.ownerId(), command.productCode()).isPresent()) {
            throw new AlreadyExistsException(
                    CatalogErrorCode.PRODUCT_CODE_EXISTS, "Product code already exists: " + command.productCode());
        }
        productStore.save(product);
        productRecordStore.save(
                product.getId(), ProductRecord.productCreated(product.allContent(), now, command.userId()));
        command.skus().forEach(sku -> skuCreationService.create(product, sku, now, command.userId()));
        return product;
    }
}

package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.invocation.AddSkuCommand;
import com.flowzati.archone.logisticsdata.application.service.SkuCreationService;
import com.flowzati.archone.logisticsdata.application.store.ProductStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Product;
import com.flowzati.archone.logisticsdata.domain.aggregate.Sku;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AddSkuUsecase {

    private final ProductStore productStore;
    private final SkuCreationService skuCreationService;
    private final BusinessClock clock;

    public AddSkuUsecase(ProductStore productStore, SkuCreationService skuCreationService, BusinessClock clock) {
        this.productStore = productStore;
        this.skuCreationService = skuCreationService;
        this.clock = clock;
    }

    @Transactional
    public Sku add(AddSkuCommand command) {
        Product product = productStore
                .findByCode(command.ownerId(), command.productCode())
                .orElseThrow(() -> new NotFoundException(
                        CatalogErrorCode.PRODUCT_NOT_FOUND, "Product not found: " + command.productCode()));
        return skuCreationService.create(product, command.sku(), clock.instant(), command.userId());
    }
}

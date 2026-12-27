package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.store.ProductRecordStore;
import com.flowzati.archone.logisticsdata.application.store.ProductStore;
import com.flowzati.archone.logisticsdata.domain.valueobject.ProductRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ListProductRecordsUsecase {

    private final ProductStore productStore;
    private final ProductRecordStore productRecordStore;

    public ListProductRecordsUsecase(ProductStore productStore, ProductRecordStore productRecordStore) {
        this.productStore = productStore;
        this.productRecordStore = productRecordStore;
    }

    public List<ProductRecord> listByProduct(UUID ownerId, String productCode) {
        return productStore
                .findByCode(ownerId, productCode)
                .map(product -> productRecordStore.findByProduct(product.getId()))
                .orElseThrow(() ->
                        new NotFoundException(CatalogErrorCode.PRODUCT_NOT_FOUND, "Product not found: " + productCode));
    }
}

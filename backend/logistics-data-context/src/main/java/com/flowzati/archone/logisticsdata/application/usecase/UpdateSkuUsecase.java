package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.invocation.UpdateSkuCommand;
import com.flowzati.archone.logisticsdata.application.service.SkuScanCodeService;
import com.flowzati.archone.logisticsdata.application.store.ProductRecordStore;
import com.flowzati.archone.logisticsdata.application.store.ProductStore;
import com.flowzati.archone.logisticsdata.application.store.SkuStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Product;
import com.flowzati.archone.logisticsdata.domain.aggregate.Sku;
import com.flowzati.archone.logisticsdata.domain.valueobject.ProductRecord;
import com.flowzati.archone.logisticsdata.domain.valueobject.RecordedChange;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UpdateSkuUsecase {

    private final ProductStore productStore;
    private final SkuStore skuStore;
    private final ProductRecordStore productRecordStore;
    private final SkuScanCodeService skuScanCodeService;
    private final BusinessClock clock;

    public UpdateSkuUsecase(
            ProductStore productStore,
            SkuStore skuStore,
            ProductRecordStore productRecordStore,
            SkuScanCodeService skuScanCodeService,
            BusinessClock clock) {
        this.productStore = productStore;
        this.skuStore = skuStore;
        this.productRecordStore = productRecordStore;
        this.skuScanCodeService = skuScanCodeService;
        this.clock = clock;
    }

    /** 內容都沒有改變時不新增紀錄。 */
    @Transactional
    public Sku update(UpdateSkuCommand command) {
        Product product = productStore
                .findByCode(command.ownerId(), command.productCode())
                .orElseThrow(() -> new NotFoundException(
                        CatalogErrorCode.PRODUCT_NOT_FOUND, "Product not found: " + command.productCode()));
        Sku before = skuStore.findByCodeForUpdate(command.ownerId(), command.skuCode())
                .filter(sku -> sku.getProductCode().equals(command.productCode()))
                .orElseThrow(() ->
                        new NotFoundException(CatalogErrorCode.SKU_NOT_FOUND, "SKU not found: " + command.skuCode()));
        Sku after = before.withDetails(command.specName(), command.weightGram(), command.barcode());
        List<RecordedChange> changes = after.changesFrom(before);
        if (changes.isEmpty()) {
            return before;
        }
        skuScanCodeService.requireUnambiguous(after);
        skuStore.save(after);
        productRecordStore.save(
                product.getId(),
                ProductRecord.skuUpdated(
                        after.getSkuCode(), changes, command.reason(), clock.instant(), command.userId()));
        return after;
    }
}

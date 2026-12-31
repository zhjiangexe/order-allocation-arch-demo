package com.flowzati.archone.logisticsdata.application.service;

import com.flowzati.archone.foundation.error.AlreadyExistsException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.invocation.NewSku;
import com.flowzati.archone.logisticsdata.application.store.ProductRecordStore;
import com.flowzati.archone.logisticsdata.application.store.SkuStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Product;
import com.flowzati.archone.logisticsdata.domain.aggregate.Sku;
import com.flowzati.archone.logisticsdata.domain.valueobject.ProductRecord;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** 新增規格並留下紀錄；新增商品與加開規格共用，交易由呼叫的 use case 負責。 */
@Service
public class SkuCreationService {

    private final SkuStore skuStore;
    private final ProductRecordStore productRecordStore;
    private final SkuScanCodeService skuScanCodeService;

    public SkuCreationService(
            SkuStore skuStore, ProductRecordStore productRecordStore, SkuScanCodeService skuScanCodeService) {
        this.skuStore = skuStore;
        this.productRecordStore = productRecordStore;
        this.skuScanCodeService = skuScanCodeService;
    }

    public Sku create(Product product, NewSku newSku, Instant now, UUID userId) {
        Sku sku = new Sku(
                IdGenerator.nextId(),
                product.getOwnerId(),
                newSku.skuCode(),
                product.getProductCode(),
                newSku.specName(),
                newSku.weightGram(),
                newSku.barcode());
        if (skuStore.findByCode(product.getOwnerId(), newSku.skuCode()).isPresent()) {
            throw new AlreadyExistsException(
                    CatalogErrorCode.SKU_CODE_EXISTS, "SKU code already exists: " + newSku.skuCode());
        }
        skuScanCodeService.requireUnambiguous(sku);
        skuStore.save(sku);
        productRecordStore.save(
                product.getId(), ProductRecord.skuAdded(sku.getSkuCode(), sku.allContent(), now, userId));
        return sku;
    }
}

package com.flowzati.archone.logisticsdata.application.service;

import com.flowzati.archone.foundation.error.AlreadyExistsException;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.store.SkuStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Sku;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/**
 * 現場掃描時，條碼與規格編碼都能用來認出一個規格，所以同一個貨主底下這兩種值合起來不能重複。
 *
 * <p>交易由呼叫的 use case 負責。
 */
@Service
public class SkuScanCodeService {

    private final SkuStore skuStore;

    public SkuScanCodeService(SkuStore skuStore) {
        this.skuStore = skuStore;
    }

    /** 這個規格的編碼與條碼，都不能是同一個貨主另一個規格的編碼或條碼。 */
    public void requireUnambiguous(Sku sku) {
        Stream.of(sku.getSkuCode(), sku.getBarcode())
                .filter(Objects::nonNull)
                .forEach(code -> skuStore.findByScannableCode(sku.getOwnerId(), code).stream()
                        .filter(other -> !other.getId().equals(sku.getId()))
                        .findFirst()
                        .ifPresent(other -> {
                            throw new AlreadyExistsException(
                                    CatalogErrorCode.SKU_BARCODE_EXISTS,
                                    "Code " + code + " already identifies SKU " + other.getSkuCode());
                        }));
    }
}

package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.invocation.UpdateProductCommand;
import com.flowzati.archone.logisticsdata.application.store.ProductRecordStore;
import com.flowzati.archone.logisticsdata.application.store.ProductStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Product;
import com.flowzati.archone.logisticsdata.domain.valueobject.ProductRecord;
import com.flowzati.archone.logisticsdata.domain.valueobject.RecordedChange;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UpdateProductUsecase {

    private final ProductStore productStore;
    private final ProductRecordStore productRecordStore;
    private final BusinessClock clock;

    public UpdateProductUsecase(ProductStore productStore, ProductRecordStore productRecordStore, BusinessClock clock) {
        this.productStore = productStore;
        this.productRecordStore = productRecordStore;
        this.clock = clock;
    }

    /** 內容都沒有改變時不新增紀錄。已經上架過的商品不能改是否有效期，由資料庫檢查。 */
    @Transactional
    public Product update(UpdateProductCommand command) {
        Product before = productStore
                .findByCodeForUpdate(command.ownerId(), command.productCode())
                .orElseThrow(() -> new NotFoundException(
                        CatalogErrorCode.PRODUCT_NOT_FOUND, "Product not found: " + command.productCode()));
        Product after = before.withDetails(
                command.name(),
                command.temperatureZone(),
                command.hasExpiryDate(),
                command.recountDifferenceLimit(),
                command.minRemainingDays());
        List<RecordedChange> changes = after.changesFrom(before);
        if (changes.isEmpty()) {
            return before;
        }
        productStore.save(after);
        productRecordStore.save(
                after.getId(),
                ProductRecord.productUpdated(changes, command.reason(), clock.instant(), command.userId()));
        return after;
    }
}

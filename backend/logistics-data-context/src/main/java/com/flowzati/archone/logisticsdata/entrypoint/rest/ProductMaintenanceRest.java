package com.flowzati.archone.logisticsdata.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.logisticsdata.application.invocation.AddSkuCommand;
import com.flowzati.archone.logisticsdata.application.invocation.CreateProductCommand;
import com.flowzati.archone.logisticsdata.application.invocation.UpdateProductCommand;
import com.flowzati.archone.logisticsdata.application.invocation.UpdateSkuCommand;
import com.flowzati.archone.logisticsdata.application.usecase.AddSkuUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.CreateProductUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.ListProductRecordsUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.UpdateProductUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.UpdateSkuUsecase;
import com.flowzati.archone.logisticsdata.entrypoint.rest.request.CreateProductRequest;
import com.flowzati.archone.logisticsdata.entrypoint.rest.request.NewSkuRequest;
import com.flowzati.archone.logisticsdata.entrypoint.rest.request.UpdateProductRequest;
import com.flowzati.archone.logisticsdata.entrypoint.rest.request.UpdateSkuRequest;
import com.flowzati.archone.logisticsdata.entrypoint.rest.response.ProductRecordResponse;
import com.flowzati.archone.logisticsdata.entrypoint.rest.response.ProductResponse;
import com.flowzati.archone.logisticsdata.entrypoint.rest.response.SkuResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 新增與修改商品；每次都留下紀錄。 */
@RestController
@RequestMapping("/owners/{ownerId}/products")
public class ProductMaintenanceRest {

    private final CreateProductUsecase createProductUsecase;
    private final UpdateProductUsecase updateProductUsecase;
    private final AddSkuUsecase addSkuUsecase;
    private final UpdateSkuUsecase updateSkuUsecase;
    private final ListProductRecordsUsecase listProductRecordsUsecase;
    private final CurrentUserAccess currentUserAccess;

    public ProductMaintenanceRest(
            CreateProductUsecase createProductUsecase,
            UpdateProductUsecase updateProductUsecase,
            AddSkuUsecase addSkuUsecase,
            UpdateSkuUsecase updateSkuUsecase,
            ListProductRecordsUsecase listProductRecordsUsecase,
            CurrentUserAccess currentUserAccess) {
        this.createProductUsecase = createProductUsecase;
        this.updateProductUsecase = updateProductUsecase;
        this.addSkuUsecase = addSkuUsecase;
        this.updateSkuUsecase = updateSkuUsecase;
        this.listProductRecordsUsecase = listProductRecordsUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    @PostMapping
    public ProductResponse create(
            @PathVariable(name = "ownerId") UUID ownerId, @Valid @RequestBody CreateProductRequest request) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        return ProductResponse.from(createProductUsecase.create(new CreateProductCommand(
                ownerId,
                userId(),
                request.productCode(),
                request.name(),
                request.temperatureZone(),
                request.hasExpiryDate(),
                request.recountDifferenceLimit(),
                request.minRemainingDays() == null ? 0 : request.minRemainingDays(),
                request.skus().stream().map(NewSkuRequest::toNewSku).toList())));
    }

    @PutMapping("/{productCode}")
    public ProductResponse update(
            @PathVariable(name = "ownerId") UUID ownerId,
            @PathVariable(name = "productCode") String productCode,
            @Valid @RequestBody UpdateProductRequest request) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        return ProductResponse.from(updateProductUsecase.update(new UpdateProductCommand(
                ownerId,
                userId(),
                productCode,
                request.name(),
                request.temperatureZone(),
                request.hasExpiryDate(),
                request.recountDifferenceLimit(),
                request.minRemainingDays() == null ? 0 : request.minRemainingDays(),
                request.reason())));
    }

    @PostMapping("/{productCode}/skus")
    public SkuResponse addSku(
            @PathVariable(name = "ownerId") UUID ownerId,
            @PathVariable(name = "productCode") String productCode,
            @Valid @RequestBody NewSkuRequest request) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        return SkuResponse.from(
                addSkuUsecase.add(new AddSkuCommand(ownerId, userId(), productCode, request.toNewSku())));
    }

    @PutMapping("/{productCode}/skus/{skuCode}")
    public SkuResponse updateSku(
            @PathVariable(name = "ownerId") UUID ownerId,
            @PathVariable(name = "productCode") String productCode,
            @PathVariable(name = "skuCode") String skuCode,
            @Valid @RequestBody UpdateSkuRequest request) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        return SkuResponse.from(updateSkuUsecase.update(new UpdateSkuCommand(
                ownerId,
                userId(),
                productCode,
                skuCode,
                request.specName(),
                request.weightGram(),
                request.barcode(),
                request.reason())));
    }

    /** 由新到舊。 */
    @GetMapping("/{productCode}/records")
    public List<ProductRecordResponse> listRecords(
            @PathVariable(name = "ownerId") UUID ownerId, @PathVariable(name = "productCode") String productCode) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        return listProductRecordsUsecase.listByProduct(ownerId, productCode).stream()
                .map(ProductRecordResponse::from)
                .toList();
    }

    private UUID userId() {
        return currentUserAccess.userId().orElse(null);
    }
}

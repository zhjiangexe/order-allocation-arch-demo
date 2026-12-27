package com.flowzati.archone.logisticsdata.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.logisticsdata.application.usecase.ListFacilitiesForOwnerUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.ListOwnersUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.ListProductsUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.ListSkusUsecase;
import com.flowzati.archone.logisticsdata.entrypoint.rest.response.FacilityResponse;
import com.flowzati.archone.logisticsdata.entrypoint.rest.response.OwnerResponse;
import com.flowzati.archone.logisticsdata.entrypoint.rest.response.ProductResponse;
import com.flowzati.archone.logisticsdata.entrypoint.rest.response.SkuResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 主檔的唯讀表面，供下單表單逐層選擇：貨主 → 款 → 規格。
 *
 * <p>款與規格的路徑巢狀在貨主之下，而不是 {@code /products?ownerId=…}：在 3PL 裡編碼由
 * 貨主自訂、跨貨主撞號，貨主不是一個可省略的篩選條件，而是這些資源存在的前提。巢狀路徑
 * 讓「沒有貨主就沒有款」這件事在 URL 上就成立。
 *
 * <p>這裡只有查詢；新增與修改在 {@link ProductMaintenanceRest}、{@link OwnerMaintenanceRest} 與
 * {@link FacilityMaintenanceRest}。
 */
@RestController
@RequestMapping("/owners")
public class CatalogRest {

    private final ListOwnersUsecase listOwnersUsecase;
    private final ListProductsUsecase listProductsUsecase;
    private final ListSkusUsecase listSkusUsecase;
    private final ListFacilitiesForOwnerUsecase listFacilitiesForOwnerUsecase;
    private final CurrentUserAccess currentUserAccess;

    public CatalogRest(
            ListOwnersUsecase listOwnersUsecase,
            ListProductsUsecase listProductsUsecase,
            ListSkusUsecase listSkusUsecase,
            ListFacilitiesForOwnerUsecase listFacilitiesForOwnerUsecase,
            CurrentUserAccess currentUserAccess) {
        this.listOwnersUsecase = listOwnersUsecase;
        this.listProductsUsecase = listProductsUsecase;
        this.listSkusUsecase = listSkusUsecase;
        this.listFacilitiesForOwnerUsecase = listFacilitiesForOwnerUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    @GetMapping
    public List<OwnerResponse> listOwners() {
        return listOwnersUsecase.list(currentUserAccess.accessibleOwners()).stream()
                .map(OwnerResponse::from)
                .toList();
    }

    /**
     * 查無資料時回空陣列而非 {@code 404}：這裡不區分「這個貨主沒有款」與「貨主不存在」。
     * 兩者對呼叫端的下一步相同——沒有東西可選——而區分它們要多一次貨主存在性查詢，換到的
     * 只是錯誤訊息的精確度。
     */
    @GetMapping("/{ownerId}/products")
    public List<ProductResponse> listProducts(@PathVariable(name = "ownerId") UUID ownerId) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        return listProductsUsecase.listByOwner(ownerId).stream()
                .map(ProductResponse::from)
                .toList();
    }

    /**
     * 該貨主可以指定的出貨倉。同樣巢狀在貨主之下，但理由與款、規格不同——倉庫代碼不會跨貨主
     * 撞號，這裡的前提是**指派關係**：沒有指派就不能從那個倉出貨。扁平的倉庫清單會誘使呼叫端
     * 提供該貨主出不了貨的倉。
     */
    @GetMapping("/{ownerId}/facilities")
    public List<FacilityResponse> listFacilities(@PathVariable(name = "ownerId") UUID ownerId) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        return listFacilitiesForOwnerUsecase.listByOwner(ownerId).stream()
                .map(FacilityResponse::from)
                .toList();
    }

    @GetMapping("/{ownerId}/products/{productCode}/skus")
    public List<SkuResponse> listSkus(
            @PathVariable(name = "ownerId") UUID ownerId, @PathVariable(name = "productCode") String productCode) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        return listSkusUsecase.listByProduct(ownerId, productCode).stream()
                .map(SkuResponse::from)
                .toList();
    }
}

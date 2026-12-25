package com.flowzati.archone.inventory.location.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.inventory.location.application.usecase.ListStockLocationsUsecase;
import com.flowzati.archone.inventory.location.entrypoint.rest.response.StockLocationResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 設施內部庫位的唯讀倉儲入口；URL 維持以 Facility 識別對外查詢。 */
@RestController
@RequestMapping("/facilities")
public class FacilityLocationRest {

    private final ListStockLocationsUsecase listStockLocationsUsecase;
    private final CurrentUserAccess currentUserAccess;

    public FacilityLocationRest(
            ListStockLocationsUsecase listStockLocationsUsecase, CurrentUserAccess currentUserAccess) {
        this.listStockLocationsUsecase = listStockLocationsUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    /** 沒有權限的設施與不存在的設施一樣回傳空清單，不透露它是否存在。 */
    @GetMapping("/{facilityId}/locations")
    public List<StockLocationResponse> listInternalLocations(@PathVariable(name = "facilityId") UUID facilityId) {
        if (!currentUserAccess.canAccessFacility(facilityId)) {
            return List.of();
        }
        return listStockLocationsUsecase.listInternalByFacility(facilityId).stream()
                .map(StockLocationResponse::from)
                .toList();
    }
}

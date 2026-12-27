package com.flowzati.archone.inventory.balance.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.balance.application.usecase.GetStockQuantUsecase;
import com.flowzati.archone.inventory.balance.application.usecase.ListFacilityStockUsecase;
import com.flowzati.archone.inventory.balance.entrypoint.rest.response.StockQuantResponse;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * allocation 的第一支 REST entrypoint，且刻意只有唯讀查詢——命令仍然只從 Kafka
 * entrypoint 進入，配置決策不開 HTTP 入口。
 */
@RestController
// URL 是既有 HTTP contract；這次只把內部 domain model 從 pool 改為 quant。
@RequestMapping("/stock-quants")
public class StockQuantRest {

    private final GetStockQuantUsecase getStockQuantUsecase;
    private final ListFacilityStockUsecase listFacilityStockUsecase;
    private final BusinessClock appClock;
    private final CurrentUserAccess currentUserAccess;

    public StockQuantRest(
            GetStockQuantUsecase getStockQuantUsecase,
            ListFacilityStockUsecase listFacilityStockUsecase,
            BusinessClock appClock,
            CurrentUserAccess currentUserAccess) {
        this.getStockQuantUsecase = getStockQuantUsecase;
        this.listFacilityStockUsecase = listFacilityStockUsecase;
        this.appClock = appClock;
        this.currentUserAccess = currentUserAccess;
    }

    /**
     * 這個貨主在這個倉手上的全部批，依 SKU 分組。
     *
     * <p>兩個參數都是必要的，而且都不是選用篩選。少了 {@code ownerId}，回應會把兩個貨主的貨
     * 混在一起——SKU 代碼由貨主自訂、跨貨主撞號。少了 {@code locationId}，一個多庫位設施就
     * 無法回答實際查的是哪一個庫存端點。
     *
     * <p><b>一批都沒有時回 200 與空清單，不是 404。</b>「這個倉什麼都沒放」是正常答案，不是
     * 問了不存在的東西——而那正是新倉上線時的狀態，也正是最需要打開它的時候。
     */
    @GetMapping(params = "!facilityId")
    public StockQuantResponse getStockInLocation(
            @RequestParam(name = "ownerId") UUID ownerId, @RequestParam(name = "locationId") UUID locationId) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        return StockQuantResponse.from(
                getStockQuantUsecase.getBatchesInLocation(ownerId, locationId), appClock.today());
    }

    /** 這個貨主在一個倉庫所有儲位的批；每一批都帶有自己的儲位。 */
    @GetMapping(params = "facilityId")
    public StockQuantResponse getStockInFacility(
            @RequestParam(name = "ownerId") UUID ownerId, @RequestParam(name = "facilityId") UUID facilityId) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        return StockQuantResponse.from(listFacilityStockUsecase.list(ownerId, facilityId), appClock.today());
    }
}

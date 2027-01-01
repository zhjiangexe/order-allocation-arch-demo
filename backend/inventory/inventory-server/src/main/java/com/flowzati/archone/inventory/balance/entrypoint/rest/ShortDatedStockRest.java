package com.flowzati.archone.inventory.balance.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.balance.application.usecase.ListShortDatedStockUsecase;
import com.flowzati.archone.inventory.balance.entrypoint.rest.response.ShortDatedStockResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 一個貨主在全部倉庫裡快到期的貨。 */
@RestController
@RequestMapping("/short-dated-stock")
public class ShortDatedStockRest {

    private final ListShortDatedStockUsecase listShortDatedStockUsecase;
    private final CurrentUserAccess currentUserAccess;
    private final BusinessClock clock;

    public ShortDatedStockRest(
            ListShortDatedStockUsecase listShortDatedStockUsecase,
            CurrentUserAccess currentUserAccess,
            BusinessClock clock) {
        this.listShortDatedStockUsecase = listShortDatedStockUsecase;
        this.currentUserAccess = currentUserAccess;
        this.clock = clock;
    }

    @GetMapping
    public List<ShortDatedStockResponse> list(@RequestParam(name = "ownerId") UUID ownerId) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        LocalDate today = clock.today();
        return listShortDatedStockUsecase.list(ownerId).stream()
                .map(stock -> ShortDatedStockResponse.from(stock, today))
                .toList();
    }
}

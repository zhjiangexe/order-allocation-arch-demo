package com.flowzati.archone.inventory.movement.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.movement.application.invocation.ConfirmStockCountCommand;
import com.flowzati.archone.inventory.movement.application.invocation.CountStockCommand;
import com.flowzati.archone.inventory.movement.application.invocation.ListStockRecountsQuery;
import com.flowzati.archone.inventory.movement.application.invocation.RejectStockCountCommand;
import com.flowzati.archone.inventory.movement.application.usecase.ConfirmStockCountUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.CountStockUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.ListStockRecountsUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.RejectStockCountUsecase;
import com.flowzati.archone.inventory.movement.entrypoint.rest.request.CountStockRequest;
import com.flowzati.archone.inventory.movement.entrypoint.rest.request.RejectStockCountRequest;
import com.flowzati.archone.inventory.movement.entrypoint.rest.response.StockCountResponse;
import com.flowzati.archone.inventory.movement.entrypoint.rest.response.StockRecountResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 複查：到架上重新數，差不多就更正並解開那一格，差太多由另一個人確認。 */
@RestController
@RequestMapping("/recounts")
public class StockRecountRest {

    private final ListStockRecountsUsecase listStockRecountsUsecase;
    private final CountStockUsecase countStockUsecase;
    private final ConfirmStockCountUsecase confirmStockCountUsecase;
    private final RejectStockCountUsecase rejectStockCountUsecase;
    private final CurrentUserAccess currentUserAccess;
    private final BusinessClock clock;

    public StockRecountRest(
            ListStockRecountsUsecase listStockRecountsUsecase,
            CountStockUsecase countStockUsecase,
            ConfirmStockCountUsecase confirmStockCountUsecase,
            RejectStockCountUsecase rejectStockCountUsecase,
            CurrentUserAccess currentUserAccess,
            BusinessClock clock) {
        this.listStockRecountsUsecase = listStockRecountsUsecase;
        this.countStockUsecase = countStockUsecase;
        this.confirmStockCountUsecase = confirmStockCountUsecase;
        this.rejectStockCountUsecase = rejectStockCountUsecase;
        this.currentUserAccess = currentUserAccess;
        this.clock = clock;
    }

    /** 還沒複查完的全部，接著是最近完成的。 */
    @GetMapping
    public List<StockRecountResponse> list(@RequestParam(name = "facilityId") UUID facilityId) {
        return listStockRecountsUsecase
                .list(new ListStockRecountsQuery(currentUserAccess.accessibleOwners(), facilityId))
                .stream()
                .map(StockRecountResponse::from)
                .toList();
    }

    @PostMapping("/{recountId}/counts")
    public StockCountResponse count(
            @PathVariable(name = "recountId") UUID recountId, @Valid @RequestBody CountStockRequest request) {
        return StockCountResponse.from(countStockUsecase.count(new CountStockCommand(
                request.countId(),
                recountId,
                currentUserAccess.accessibleOwners(),
                userId(),
                request.shelfVersion(),
                request.lines().stream().map(CountStockRequest.Line::toCounted).toList(),
                request.noteOrNull(),
                clock.instant())));
    }

    @PostMapping("/{recountId}/counts/{countId}/confirmation")
    public StockCountResponse confirm(
            @PathVariable(name = "recountId") UUID recountId, @PathVariable(name = "countId") UUID countId) {
        return StockCountResponse.from(confirmStockCountUsecase.confirm(new ConfirmStockCountCommand(
                recountId, countId, currentUserAccess.accessibleOwners(), userId(), clock.instant())));
    }

    @PostMapping("/{recountId}/counts/{countId}/rejection")
    public StockCountResponse reject(
            @PathVariable(name = "recountId") UUID recountId,
            @PathVariable(name = "countId") UUID countId,
            @Valid @RequestBody RejectStockCountRequest request) {
        return StockCountResponse.from(rejectStockCountUsecase.reject(new RejectStockCountCommand(
                recountId,
                countId,
                currentUserAccess.accessibleOwners(),
                userId(),
                request.reason(),
                clock.instant())));
    }

    private UUID userId() {
        return currentUserAccess.userId().orElse(null);
    }
}

package com.flowzati.archone.inventory.movement.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.balance.entrypoint.rest.response.StockRecordResponse;
import com.flowzati.archone.inventory.movement.application.invocation.CorrectStockExpiryCommand;
import com.flowzati.archone.inventory.movement.application.invocation.CorrectStockLocationCommand;
import com.flowzati.archone.inventory.movement.application.invocation.RequestStockRecountCommand;
import com.flowzati.archone.inventory.movement.application.invocation.StockCorrectionDetails;
import com.flowzati.archone.inventory.movement.application.usecase.CorrectStockExpiryUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.CorrectStockLocationUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.RequestStockRecountUsecase;
import com.flowzati.archone.inventory.movement.entrypoint.rest.request.CorrectStockExpiryRequest;
import com.flowzati.archone.inventory.movement.entrypoint.rest.request.CorrectStockLocationRequest;
import com.flowzati.archone.inventory.movement.entrypoint.rest.request.RequestStockRecountRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 庫存記錯時的處理：數量不對要求複查，儲位或效期直接更正；已保留給訂單的數量不能動。 */
@RestController
@RequestMapping("/stock-quants/{stockQuantId}")
public class StockCorrectionRest {

    private final RequestStockRecountUsecase requestStockRecountUsecase;
    private final CorrectStockLocationUsecase correctStockLocationUsecase;
    private final CorrectStockExpiryUsecase correctStockExpiryUsecase;
    private final CurrentUserAccess currentUserAccess;
    private final BusinessClock clock;

    public StockCorrectionRest(
            RequestStockRecountUsecase requestStockRecountUsecase,
            CorrectStockLocationUsecase correctStockLocationUsecase,
            CorrectStockExpiryUsecase correctStockExpiryUsecase,
            CurrentUserAccess currentUserAccess,
            BusinessClock clock) {
        this.requestStockRecountUsecase = requestStockRecountUsecase;
        this.correctStockLocationUsecase = correctStockLocationUsecase;
        this.correctStockExpiryUsecase = correctStockExpiryUsecase;
        this.currentUserAccess = currentUserAccess;
        this.clock = clock;
    }

    /** 數量不對時不直接改：那一格先停用，由人重新數過再更正。 */
    @PostMapping("/recount-requests")
    public void requestRecount(
            @PathVariable(name = "stockQuantId") UUID stockQuantId,
            @Valid @RequestBody RequestStockRecountRequest request) {
        requestStockRecountUsecase.request(new RequestStockRecountCommand(
                request.requestId(),
                stockQuantId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.reason(),
                clock.instant()));
    }

    @PostMapping("/location-correction")
    public StockRecordResponse correctLocation(
            @PathVariable(name = "stockQuantId") UUID stockQuantId,
            @Valid @RequestBody CorrectStockLocationRequest request) {
        return StockRecordResponse.from(correctStockLocationUsecase.correct(new CorrectStockLocationCommand(
                details(request.correctionId(), stockQuantId, request.reason()),
                request.quantity(),
                request.actualLocationId())));
    }

    @PostMapping("/expiry-correction")
    public StockRecordResponse correctExpiry(
            @PathVariable(name = "stockQuantId") UUID stockQuantId,
            @Valid @RequestBody CorrectStockExpiryRequest request) {
        return StockRecordResponse.from(correctStockExpiryUsecase.correct(new CorrectStockExpiryCommand(
                details(request.correctionId(), stockQuantId, request.reason()),
                request.quantity(),
                request.actualExpiryDate())));
    }

    private StockCorrectionDetails details(UUID correctionId, UUID stockQuantId, String reason) {
        return new StockCorrectionDetails(
                correctionId,
                stockQuantId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                reason);
    }
}

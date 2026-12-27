package com.flowzati.archone.inventory.movement.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.inventory.movement.application.invocation.ConfirmStockReceiptCommand;
import com.flowzati.archone.inventory.movement.application.usecase.ConfirmStockReceiptUsecase;
import com.flowzati.archone.inventory.movement.entrypoint.rest.request.ConfirmStockReceiptRequest;
import com.flowzati.archone.inventory.movement.entrypoint.rest.response.StockReceiptConfirmedResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stock context 的同步收貨入口。
 *
 * <p>HTTP 成功表示 inbound operation、move、move line、StockQuant 與 availability Outbox 已在
 * 同一交易提交；等待中的 StockMove 由 availability event 快速觸發，Scheduler 定期補漏。
 */
@RestController
@RequestMapping("/stock-receipts")
public class StockReceiptRest {

    private final ConfirmStockReceiptUsecase confirmStockReceiptUsecase;
    private final CurrentUserAccess currentUserAccess;

    public StockReceiptRest(
            ConfirmStockReceiptUsecase confirmStockReceiptUsecase, CurrentUserAccess currentUserAccess) {
        this.confirmStockReceiptUsecase = confirmStockReceiptUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    @PostMapping
    public StockReceiptConfirmedResponse confirm(@Valid @RequestBody ConfirmStockReceiptRequest request) {
        ConfirmStockReceiptCommand command = new ConfirmStockReceiptCommand(
                request.receiptId(),
                request.ownerId(),
                request.facilityId(),
                request.locationId(),
                request.sku(),
                request.inDate(),
                request.expiryDate(),
                request.quantity(),
                null,
                currentUserAccess.userId().orElse(null));
        confirmStockReceiptUsecase.execute(command);
        return new StockReceiptConfirmedResponse(request.receiptId(), request.sku(), request.quantity());
    }
}

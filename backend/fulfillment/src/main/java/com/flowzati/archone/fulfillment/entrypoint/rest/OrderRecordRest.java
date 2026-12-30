package com.flowzati.archone.fulfillment.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.fulfillment.application.invocation.VerifyOrderAccessCommand;
import com.flowzati.archone.fulfillment.application.usecase.ListOrderFulfillmentRecordsUsecase;
import com.flowzati.archone.fulfillment.application.usecase.VerifyOrderAccessUsecase;
import com.flowzati.archone.fulfillment.entrypoint.rest.response.OrderRecordResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 訂單從建立到交運的操作紀錄，由新到舊。 */
@RestController
@RequestMapping("/orders/{orderId}/records")
public class OrderRecordRest {

    private final ListOrderFulfillmentRecordsUsecase listOrderFulfillmentRecordsUsecase;
    private final VerifyOrderAccessUsecase verifyOrderAccessUsecase;
    private final CurrentUserAccess currentUserAccess;

    public OrderRecordRest(
            ListOrderFulfillmentRecordsUsecase listOrderFulfillmentRecordsUsecase,
            VerifyOrderAccessUsecase verifyOrderAccessUsecase,
            CurrentUserAccess currentUserAccess) {
        this.listOrderFulfillmentRecordsUsecase = listOrderFulfillmentRecordsUsecase;
        this.verifyOrderAccessUsecase = verifyOrderAccessUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    @GetMapping
    public List<OrderRecordResponse> list(@PathVariable(name = "orderId") UUID orderId) {
        verifyOrderAccessUsecase.verify(new VerifyOrderAccessCommand(orderId, currentUserAccess.accessibleOwners()));
        return listOrderFulfillmentRecordsUsecase.list(orderId).stream()
                .map(OrderRecordResponse::from)
                .toList();
    }
}

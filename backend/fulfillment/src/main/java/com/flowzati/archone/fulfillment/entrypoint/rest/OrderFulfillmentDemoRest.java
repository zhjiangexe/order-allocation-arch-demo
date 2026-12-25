package com.flowzati.archone.fulfillment.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.fulfillment.application.invocation.VerifyOrderAccessCommand;
import com.flowzati.archone.fulfillment.application.usecase.GetOrderFulfillmentUsecase;
import com.flowzati.archone.fulfillment.application.usecase.VerifyOrderAccessUsecase;
import com.flowzati.archone.fulfillment.entrypoint.rest.response.OrderFulfillmentResponse;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** DEMO 專用的跨 Context fulfillment read API。 */
@RestController
@RequestMapping("/demo/orders")
public class OrderFulfillmentDemoRest {

    private final GetOrderFulfillmentUsecase queryService;
    private final VerifyOrderAccessUsecase verifyOrderAccessUsecase;
    private final CurrentUserAccess currentUserAccess;

    public OrderFulfillmentDemoRest(
            GetOrderFulfillmentUsecase queryService,
            VerifyOrderAccessUsecase verifyOrderAccessUsecase,
            CurrentUserAccess currentUserAccess) {
        this.queryService = queryService;
        this.verifyOrderAccessUsecase = verifyOrderAccessUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    @GetMapping("/{orderId}/fulfillment")
    public OrderFulfillmentResponse getFulfillment(@PathVariable(name = "orderId") UUID orderId) {
        verifyOrderAccessUsecase.verify(new VerifyOrderAccessCommand(orderId, currentUserAccess.accessibleOwners()));
        var result = queryService.query(orderId);
        return new OrderFulfillmentResponse(
                result.order(),
                result.stockOperation(),
                result.shipments(),
                result.temporalWorkflow(),
                result.workflowQueryStatus());
    }
}

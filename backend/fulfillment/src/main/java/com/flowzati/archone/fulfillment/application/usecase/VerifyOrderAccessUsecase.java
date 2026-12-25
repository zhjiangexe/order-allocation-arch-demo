package com.flowzati.archone.fulfillment.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.fulfillment.application.enums.FulfillmentApplicationErrorCode;
import com.flowzati.archone.fulfillment.application.invocation.VerifyOrderAccessCommand;
import com.flowzati.archone.ordering.api.query.OrderQueryApi;
import org.springframework.stereotype.Service;

/** 訂單屬於可存取的貨主才放行；否則當作訂單不存在。不限貨主時不查訂單。 */
@Service
public class VerifyOrderAccessUsecase {

    private final OrderQueryApi orderQueryApi;

    public VerifyOrderAccessUsecase(OrderQueryApi orderQueryApi) {
        this.orderQueryApi = orderQueryApi;
    }

    public void verify(VerifyOrderAccessCommand command) {
        if (command.owners().unrestricted()) {
            return;
        }
        if (!command.owners().includes(orderQueryApi.get(command.orderId()).ownerId())) {
            throw new NotFoundException(
                    FulfillmentApplicationErrorCode.ORDER_NOT_FOUND, "Order not found: " + command.orderId());
        }
    }
}

package com.flowzati.archone.architecture.fixture.violation.parameterlessbyreference.entrypoint.rest;

import com.flowzati.archone.architecture.fixture.violation.parameterlessbyreference.application.usecase.ExpireShipmentsUsecase;

/** 以 method reference 觸發不收參數的批次：只看 method call 會漏掉。 */
public class ShipmentRest {
    private final ExpireShipmentsUsecase expireShipmentsUsecase;

    public ShipmentRest(ExpireShipmentsUsecase expireShipmentsUsecase) {
        this.expireShipmentsUsecase = expireShipmentsUsecase;
    }

    public Runnable expire() {
        return expireShipmentsUsecase::execute;
    }
}

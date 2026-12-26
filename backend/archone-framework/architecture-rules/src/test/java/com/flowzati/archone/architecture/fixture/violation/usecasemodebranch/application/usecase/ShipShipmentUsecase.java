package com.flowzati.archone.architecture.fixture.violation.usecasemodebranch.application.usecase;

import com.flowzati.archone.foundation.configuration.FulfillmentOrchestrationMode.Driver;

/** Usecase 依模式走不同分支：兩種模式的業務結果可能不同。 */
public class ShipShipmentUsecase {
    private final Driver driver;

    public ShipShipmentUsecase(Driver driver) {
        this.driver = driver;
    }
}

package com.flowzati.archone.architecture.fixture.violation.usecasemodecondition.application.usecase;

/** Usecase 只在其中一種模式存在：另一種模式無法共用同一份業務規則。 */
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "archone.fulfillment.orchestration-mode",
        havingValue = "events")
public class ShipShipmentUsecase {}

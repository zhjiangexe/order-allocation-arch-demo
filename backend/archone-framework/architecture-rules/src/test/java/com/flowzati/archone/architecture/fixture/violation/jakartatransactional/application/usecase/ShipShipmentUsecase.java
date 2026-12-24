package com.flowzati.archone.architecture.fixture.violation.jakartatransactional.application.usecase;

/** 使用 jakarta.transaction 的 @Transactional，與其他地方的 Spring @Transactional 混用。 */
public class ShipShipmentUsecase {
    @jakarta.transaction.Transactional
    public void execute() {}
}

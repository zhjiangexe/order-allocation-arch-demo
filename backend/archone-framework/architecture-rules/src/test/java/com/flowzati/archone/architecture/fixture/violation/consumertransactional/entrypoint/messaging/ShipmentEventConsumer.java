package com.flowzati.archone.architecture.fixture.violation.consumertransactional.entrypoint.messaging;

/** Consumer 自己開交易；交易應由 Usecase 宣告，inbox 交易由 messaging 框架管理。 */
public class ShipmentEventConsumer {
    @org.springframework.transaction.annotation.Transactional
    public void on(String event) {}
}

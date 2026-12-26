package com.flowzati.archone.architecture.fixture.violation.adaptermodecondition.infrastructure.messaging;

/** 發布端自己判斷模式：使用它的 Usecase 被迫跟著判斷，否則另一種模式無法啟動。 */
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "archone.fulfillment.orchestration-mode",
        havingValue = "events")
public class ShipmentIntegrationEventAdapter {}

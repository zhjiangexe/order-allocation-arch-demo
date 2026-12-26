package com.flowzati.archone.architecture.fixture.violation.rawmodeconditionrepeated.entrypoint.schedule;

/** 與其他條件並列、並拆成 prefix 與 value 時也要擋下。 */
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        prefix = "archone.fulfillment",
        value = "orchestration-mode",
        havingValue = "events")
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "archone.shipment.resend-enabled",
        havingValue = "true")
public class ShipmentResendScheduler {}

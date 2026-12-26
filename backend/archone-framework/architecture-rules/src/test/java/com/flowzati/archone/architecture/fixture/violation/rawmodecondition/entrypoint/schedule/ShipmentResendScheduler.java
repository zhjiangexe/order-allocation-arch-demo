package com.flowzati.archone.architecture.fixture.violation.rawmodecondition.entrypoint.schedule;

/** 直接用設定值判斷模式：容易漏掉沒有設定時的預設值。 */
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "archone.fulfillment.orchestration-mode",
        havingValue = "events")
public class ShipmentResendScheduler {}

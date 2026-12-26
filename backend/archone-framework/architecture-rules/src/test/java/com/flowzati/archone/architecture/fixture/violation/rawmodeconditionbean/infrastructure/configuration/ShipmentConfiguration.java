package com.flowzati.archone.architecture.fixture.violation.rawmodeconditionbean.infrastructure.configuration;

/** 寫在 bean 方法上的設定值判斷也要擋下。 */
public class ShipmentConfiguration {

    @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
            name = "archone.fulfillment.orchestration-mode",
            havingValue = "temporal")
    public Object shipmentWorkflow() {
        return new Object();
    }
}

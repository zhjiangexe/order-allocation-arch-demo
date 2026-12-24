package com.flowzati.archone.architecture.fixture.violation.domainbootstrap.domain.aggregate;

/** Domain 依賴 bootstrap：舊的負向清單（application、entrypoint、infrastructure）擋不到，正向「只能依賴 domain」擋得到。 */
public class Shipment {
    com.flowzati.archone.architecture.fixture.violation.domainbootstrap.bootstrap.ShippingMetrics metrics;
}

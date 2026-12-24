package com.flowzati.archone.architecture.fixture.violation.valueobjectaggregate.domain.valueobject;

/** Value object 依賴 aggregate：方向反了。 */
public record ShipmentSummary(
        com.flowzati.archone.architecture.fixture.violation.valueobjectaggregate.domain.aggregate.Shipment shipment) {}

package com.flowzati.archone.architecture.fixture.violation.persistencecontract.infrastructure.persistence.jpa.store;

/** Persistence 直接依賴 versioned contract：contract 只屬於 messaging 邊界。 */
public class ShipmentStoreAdapter {
    com.flowzati.archone.contracts.fixture.v1.FixtureOrderPlacedV1 contract;
}

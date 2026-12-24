package com.flowzati.archone.architecture.fixture.violation.crossinfrastructure.infrastructure.persistence.jpa.store;

/** Persistence 依賴 messaging：只有 infrastructure.configuration 可以跨子套件組裝。 */
public class ShipmentStoreAdapter {
    com.flowzati.archone.architecture.fixture.violation.crossinfrastructure.infrastructure.messaging
                    .ShipmentShippedIntegrationEventAdapter
            adapter;
}

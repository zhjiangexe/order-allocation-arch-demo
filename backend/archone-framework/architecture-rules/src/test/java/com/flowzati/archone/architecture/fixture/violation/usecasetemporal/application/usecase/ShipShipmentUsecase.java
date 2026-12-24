package com.flowzati.archone.architecture.fixture.violation.usecasetemporal.application.usecase;

/** Usecase 直接用 Temporal client，繞過 application.port。 */
public class ShipShipmentUsecase {
    private final io.temporal.client.WorkflowClient workflowClient;

    public ShipShipmentUsecase(io.temporal.client.WorkflowClient workflowClient) {
        this.workflowClient = workflowClient;
    }
}

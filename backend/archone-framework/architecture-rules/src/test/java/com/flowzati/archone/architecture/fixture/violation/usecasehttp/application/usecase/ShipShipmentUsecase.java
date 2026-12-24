package com.flowzati.archone.architecture.fixture.violation.usecasehttp.application.usecase;

/** Usecase 拋 HTTP 例外：HTTP 語意屬於 entrypoint.rest。 */
public class ShipShipmentUsecase {
    public void execute() {
        throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT);
    }
}

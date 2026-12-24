package com.flowzati.archone.architecture.fixture.violation.schedulebypass.application.service;

/** 在 service 掛 @Scheduled，繞過 entrypoint.schedule。 */
public class ShipmentExpiryService {
    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 1000)
    public void expire() {}
}

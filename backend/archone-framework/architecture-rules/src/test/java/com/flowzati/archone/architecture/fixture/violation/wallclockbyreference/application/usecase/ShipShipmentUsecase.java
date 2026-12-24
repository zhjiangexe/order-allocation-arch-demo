package com.flowzati.archone.architecture.fixture.violation.wallclockbyreference.application.usecase;

import java.time.Instant;
import java.util.function.Supplier;

/** 以 method reference 讀系統時鐘也算。 */
public class ShipShipmentUsecase {
    private final Supplier<Instant> clock = Instant::now;
}

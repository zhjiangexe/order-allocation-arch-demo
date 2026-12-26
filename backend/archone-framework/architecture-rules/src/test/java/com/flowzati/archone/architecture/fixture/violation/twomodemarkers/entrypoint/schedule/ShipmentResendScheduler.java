package com.flowzati.archone.architecture.fixture.violation.twomodemarkers.entrypoint.schedule;

/** 兩種模式互斥，同時標註的類別永遠不會啟用。 */
@com.flowzati.archone.support.spring.orchestration.EnabledInEventsMode
@com.flowzati.archone.support.spring.orchestration.EnabledInTemporalMode
public class ShipmentResendScheduler {}

package com.flowzati.archone.logisticsdata.application.invocation;

import java.util.UUID;

public record UpdateFacilityCommand(UUID facilityId, UUID userId, String code, String name, String reason) {}

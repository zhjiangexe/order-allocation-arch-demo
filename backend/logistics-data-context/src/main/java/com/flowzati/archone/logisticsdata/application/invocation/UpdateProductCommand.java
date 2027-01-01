package com.flowzati.archone.logisticsdata.application.invocation;

import com.flowzati.archone.logisticsdata.domain.enums.TemperatureZoneType;
import java.util.UUID;

public record UpdateProductCommand(
        UUID ownerId,
        UUID userId,
        String productCode,
        String name,
        TemperatureZoneType temperatureZone,
        boolean hasExpiryDate,
        Integer recountDifferenceLimit,
        int minRemainingDays,
        String reason) {}

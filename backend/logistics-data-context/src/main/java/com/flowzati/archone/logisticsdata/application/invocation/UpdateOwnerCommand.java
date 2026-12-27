package com.flowzati.archone.logisticsdata.application.invocation;

import com.flowzati.archone.logisticsdata.domain.valueobject.OwnerDetails;
import java.util.UUID;

public record UpdateOwnerCommand(UUID ownerId, UUID userId, OwnerDetails details, String reason) {}

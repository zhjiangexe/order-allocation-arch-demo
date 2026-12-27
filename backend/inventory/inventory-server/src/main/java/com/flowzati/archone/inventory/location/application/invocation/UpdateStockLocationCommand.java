package com.flowzati.archone.inventory.location.application.invocation;

import java.util.UUID;

public record UpdateStockLocationCommand(
        UUID facilityId, UUID locationId, UUID userId, String code, String name, String reason) {}

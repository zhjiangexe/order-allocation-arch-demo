package com.flowzati.archone.inventory.movement.application.invocation;

import java.util.UUID;

public record CreateStockLocationCommand(UUID facilityId, UUID userId, String code, String name) {}

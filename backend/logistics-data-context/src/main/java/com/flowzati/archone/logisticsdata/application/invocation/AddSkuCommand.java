package com.flowzati.archone.logisticsdata.application.invocation;

import java.util.UUID;

public record AddSkuCommand(UUID ownerId, UUID userId, String productCode, NewSku sku) {}

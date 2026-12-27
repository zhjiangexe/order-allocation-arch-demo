package com.flowzati.archone.logisticsdata.application.invocation;

import java.util.UUID;

public record UpdateSkuCommand(
        UUID ownerId,
        UUID userId,
        String productCode,
        String skuCode,
        String specName,
        int weightGram,
        String reason) {}

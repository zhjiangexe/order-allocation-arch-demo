package com.flowzati.archone.inventory.movement.application.result;

import java.util.UUID;

/** 正在等複查的一格。 */
public record OpenRecount(UUID recountId, UUID ownerId, UUID facilityId, UUID locationId, String skuCode) {}

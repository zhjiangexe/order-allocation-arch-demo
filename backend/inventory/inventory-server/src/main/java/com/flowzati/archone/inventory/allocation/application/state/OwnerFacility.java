package com.flowzati.archone.inventory.allocation.application.state;

import java.util.UUID;

/** 一個貨主放在一座倉庫的貨。 */
public record OwnerFacility(UUID ownerId, UUID facilityId) {

    public OwnerFacility {
        if (ownerId == null || facilityId == null) {
            throw new IllegalArgumentException("Owner and facility are required");
        }
    }
}

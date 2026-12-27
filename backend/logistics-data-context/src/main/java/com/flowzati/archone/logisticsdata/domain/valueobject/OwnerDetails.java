package com.flowzati.archone.logisticsdata.domain.valueobject;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** 貨主可以修改的內容，包含能使用的倉庫。 */
public record OwnerDetails(String code, String name, List<UUID> facilityIds) {

    public OwnerDetails {
        if (code == null || code.isBlank() || name == null || name.isBlank()) {
            throw new IllegalArgumentException("Owner code and name are required");
        }
        // 固定順序，勾選的先後不同不算修改。
        facilityIds = facilityIds.stream().distinct().sorted().toList();
    }

    /** 這裡有、另一份沒有的倉庫。 */
    public List<UUID> facilityIdsNotIn(Collection<UUID> others) {
        return facilityIds.stream()
                .filter(facilityId -> !others.contains(facilityId))
                .toList();
    }
}

package com.flowzati.archone.foundation.access;

import java.util.Optional;
import java.util.UUID;

/**
 * 發出目前請求的使用者可存取的範圍，由部署提供；只給 REST 入口使用。
 *
 * <p>Kafka consumer、排程與 Temporal activity 不是由使用者發起，不得使用。
 */
public interface CurrentUserAccess {

    /** 用來記錄是誰操作的；沒有登入功能的部署是空的。 */
    Optional<UUID> userId();

    AccessibleOwners accessibleOwners();

    /** 是否為可存取貨主使用的設施。 */
    boolean canAccessFacility(UUID facilityId);
}

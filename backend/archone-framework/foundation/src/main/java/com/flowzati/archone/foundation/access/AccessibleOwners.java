package com.flowzati.archone.foundation.access;

import com.flowzati.archone.foundation.error.BusinessAccessDeniedException;
import java.util.Set;
import java.util.UUID;

/**
 * 呼叫者可存取的貨主。
 *
 * <p>「不限貨主」與「一個貨主都沒有」必須分得出來，所以空的 {@code ownerIds} 不代表不限貨主。
 */
public record AccessibleOwners(boolean unrestricted, Set<UUID> ownerIds) {

    private static final AccessibleOwners ALL = new AccessibleOwners(true, Set.of());

    public AccessibleOwners {
        ownerIds = Set.copyOf(ownerIds);
        if (unrestricted && !ownerIds.isEmpty()) {
            throw new IllegalArgumentException("Unrestricted access must not list owners");
        }
    }

    public static AccessibleOwners all() {
        return ALL;
    }

    public static AccessibleOwners only(Set<UUID> ownerIds) {
        return new AccessibleOwners(false, ownerIds);
    }

    public boolean includes(UUID ownerId) {
        return unrestricted || ownerIds.contains(ownerId);
    }

    /** 呼叫者指定了貨主時使用：沒有權限就拒絕，而不是回傳空結果。 */
    public void requireAccess(UUID ownerId) {
        if (!includes(ownerId)) {
            throw new BusinessAccessDeniedException(
                    AccessErrorCode.OWNER_ACCESS_DENIED, "No access to owner: " + ownerId);
        }
    }

    /**
     * 清單查詢的貨主範圍。
     *
     * @param ownerId 呼叫者指定的貨主；{@code null} 表示所有可存取的貨主
     */
    public AccessibleOwners narrowTo(UUID ownerId) {
        if (ownerId == null) {
            return this;
        }
        requireAccess(ownerId);
        return only(Set.of(ownerId));
    }
}

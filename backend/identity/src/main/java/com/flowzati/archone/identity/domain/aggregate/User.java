package com.flowzati.archone.identity.domain.aggregate;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.identity.domain.enums.Role;
import java.util.Set;
import java.util.UUID;

/** 能登入 Archone 的人。只保存密碼的雜湊值，不接觸明文密碼。 */
public class User {

    private final UUID id;
    private final String username;
    private final String displayName;
    private final String passwordHash;
    private final Role role;
    private final boolean enabled;
    private final Set<UUID> ownerIds;

    /** @param ownerIds 可存取的貨主；只有 Owner Staff 需要，其他角色必須是空的 */
    public User(
            UUID id,
            String username,
            String displayName,
            String passwordHash,
            Role role,
            boolean enabled,
            Set<UUID> ownerIds) {
        if (id == null) {
            throw new IllegalArgumentException("User ID is required");
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Username is required");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("User display name is required");
        }
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("User password hash is required");
        }
        if (role == null) {
            throw new IllegalArgumentException("User role is required");
        }
        if (role != Role.OWNER_STAFF && !ownerIds.isEmpty()) {
            throw new IllegalArgumentException("Only owner staff can be limited to owners");
        }
        this.id = id;
        this.username = username;
        this.displayName = displayName;
        this.passwordHash = passwordHash;
        this.role = role;
        this.enabled = enabled;
        this.ownerIds = Set.copyOf(ownerIds);
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Set<UUID> getOwnerIds() {
        return ownerIds;
    }

    /** Owner Staff 只能存取被指定的貨主；沒有指定時一個都不能存取。 */
    public AccessibleOwners accessibleOwners() {
        return role == Role.OWNER_STAFF ? AccessibleOwners.only(ownerIds) : AccessibleOwners.all();
    }
}

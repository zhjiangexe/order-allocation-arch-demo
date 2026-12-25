package com.flowzati.archone.identity.domain.aggregate;

import com.flowzati.archone.identity.domain.enums.Role;
import java.util.UUID;

/** 能登入 Archone 的人。只保存密碼的雜湊值，不接觸明文密碼。 */
public class User {

    private final UUID id;
    private final String username;
    private final String displayName;
    private final String passwordHash;
    private final Role role;
    private final boolean enabled;

    public User(UUID id, String username, String displayName, String passwordHash, Role role, boolean enabled) {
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
        this.id = id;
        this.username = username;
        this.displayName = displayName;
        this.passwordHash = passwordHash;
        this.role = role;
        this.enabled = enabled;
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
}

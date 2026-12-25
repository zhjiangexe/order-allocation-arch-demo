package com.flowzati.archone.bootstrap.security;

import com.flowzati.archone.identity.domain.aggregate.User;
import com.flowzati.archone.identity.domain.enums.Role;
import java.util.UUID;

record CurrentUserResponse(UUID userId, String displayName, Role role) {

    static CurrentUserResponse from(User user) {
        return new CurrentUserResponse(user.getId(), user.getDisplayName(), user.getRole());
    }
}

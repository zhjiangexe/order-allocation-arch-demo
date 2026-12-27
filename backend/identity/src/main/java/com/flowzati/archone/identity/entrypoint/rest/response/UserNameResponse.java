package com.flowzati.archone.identity.entrypoint.rest.response;

import com.flowzati.archone.identity.domain.aggregate.User;
import java.util.UUID;

public record UserNameResponse(UUID userId, String displayName) {

    public static UserNameResponse from(User user) {
        return new UserNameResponse(user.getId(), user.getDisplayName());
    }
}

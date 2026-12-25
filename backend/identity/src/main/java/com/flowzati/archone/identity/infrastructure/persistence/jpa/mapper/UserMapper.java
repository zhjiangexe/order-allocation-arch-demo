package com.flowzati.archone.identity.infrastructure.persistence.jpa.mapper;

import com.flowzati.archone.identity.domain.aggregate.User;
import com.flowzati.archone.identity.infrastructure.persistence.jpa.model.UserEntity;

public final class UserMapper {

    private UserMapper() {}

    public static UserEntity toEntity(User user) {
        return new UserEntity(
                user.getId(),
                user.getUsername(),
                user.getDisplayName(),
                user.getPasswordHash(),
                user.getRole(),
                user.isEnabled(),
                user.getOwnerIds());
    }

    public static User toDomain(UserEntity entity) {
        return new User(
                entity.getId(),
                entity.getUsername(),
                entity.getDisplayName(),
                entity.getPasswordHash(),
                entity.getRole(),
                entity.isEnabled(),
                entity.getOwnerIds());
    }
}

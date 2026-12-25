package com.flowzati.archone.identity.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.identity.infrastructure.persistence.jpa.model.UserEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaUserRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByUsername(String username);
}

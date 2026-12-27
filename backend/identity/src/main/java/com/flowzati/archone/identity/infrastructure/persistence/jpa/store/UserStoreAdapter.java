package com.flowzati.archone.identity.infrastructure.persistence.jpa.store;

import com.flowzati.archone.identity.application.store.UserStore;
import com.flowzati.archone.identity.domain.aggregate.User;
import com.flowzati.archone.identity.infrastructure.persistence.jpa.mapper.UserMapper;
import com.flowzati.archone.identity.infrastructure.persistence.jpa.repository.JpaUserRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class UserStoreAdapter implements UserStore {

    private final JpaUserRepository repository;

    public UserStoreAdapter(JpaUserRepository repository) {
        this.repository = repository;
    }

    @Override
    public void save(User user) {
        repository.save(UserMapper.toEntity(user));
    }

    @Override
    public Optional<User> findById(UUID userId) {
        return repository.findById(userId).map(UserMapper::toDomain);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return repository.findByUsername(username).map(UserMapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> findByIds(Set<UUID> userIds) {
        return repository.findAllById(userIds).stream()
                .map(UserMapper::toDomain)
                .toList();
    }
}

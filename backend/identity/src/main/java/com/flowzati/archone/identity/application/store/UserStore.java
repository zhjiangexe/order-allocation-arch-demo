package com.flowzati.archone.identity.application.store;

import com.flowzati.archone.identity.domain.aggregate.User;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface UserStore {

    void save(User user);

    Optional<User> findById(UUID userId);

    Optional<User> findByUsername(String username);

    List<User> findByIds(Set<UUID> userIds);
}

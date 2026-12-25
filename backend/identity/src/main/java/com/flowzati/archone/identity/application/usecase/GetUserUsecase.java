package com.flowzati.archone.identity.application.usecase;

import com.flowzati.archone.identity.application.store.UserStore;
import com.flowzati.archone.identity.domain.aggregate.User;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class GetUserUsecase {

    private final UserStore userStore;

    public GetUserUsecase(UserStore userStore) {
        this.userStore = userStore;
    }

    public Optional<User> get(UUID userId) {
        return userStore.findById(userId);
    }
}

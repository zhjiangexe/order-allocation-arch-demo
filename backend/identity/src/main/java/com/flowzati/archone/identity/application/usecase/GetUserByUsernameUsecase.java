package com.flowzati.archone.identity.application.usecase;

import com.flowzati.archone.identity.application.store.UserStore;
import com.flowzati.archone.identity.domain.aggregate.User;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class GetUserByUsernameUsecase {

    private final UserStore userStore;

    public GetUserByUsernameUsecase(UserStore userStore) {
        this.userStore = userStore;
    }

    public Optional<User> get(String username) {
        return userStore.findByUsername(username);
    }
}

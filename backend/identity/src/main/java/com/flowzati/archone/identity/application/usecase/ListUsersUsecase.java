package com.flowzati.archone.identity.application.usecase;

import com.flowzati.archone.identity.application.store.UserStore;
import com.flowzati.archone.identity.domain.aggregate.User;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ListUsersUsecase {

    private final UserStore userStore;

    public ListUsersUsecase(UserStore userStore) {
        this.userStore = userStore;
    }

    /** 查不到的編號不回傳。 */
    public List<User> listByIds(Set<UUID> userIds) {
        return userStore.findByIds(userIds);
    }
}

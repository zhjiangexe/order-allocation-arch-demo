package com.flowzati.archone.identity.entrypoint.rest;

import com.flowzati.archone.identity.application.usecase.ListUsersUsecase;
import com.flowzati.archone.identity.entrypoint.rest.response.UserNameResponse;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 把紀錄上的使用者編號換成姓名。
 *
 * <p>只能用編號查，不能列出所有人：看得到紀錄的人才會知道編號，貨主人員因此查不到其他貨主有哪些人。
 */
@RestController
@RequestMapping("/user-names")
public class UserNameRest {

    private static final int MAX_USERS = 50;

    private final ListUsersUsecase listUsersUsecase;

    public UserNameRest(ListUsersUsecase listUsersUsecase) {
        this.listUsersUsecase = listUsersUsecase;
    }

    @GetMapping
    public List<UserNameResponse> list(@RequestParam(name = "userId") Set<UUID> userIds) {
        if (userIds.size() > MAX_USERS) {
            throw new IllegalArgumentException("At most " + MAX_USERS + " users can be looked up at once");
        }
        return listUsersUsecase.listByIds(userIds).stream()
                .map(UserNameResponse::from)
                .toList();
    }
}

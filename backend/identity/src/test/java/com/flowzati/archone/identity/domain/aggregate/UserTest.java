package com.flowzati.archone.identity.domain.aggregate;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.identity.domain.enums.Role;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("User")
class UserTest {

    private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    @DisplayName("識別碼為必填")
    void rejectsMissingId() {
        assertThatThrownBy(() -> new User(null, "amy", "Amy", "hash", Role.OWNER_STAFF, true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("User ID");
    }

    @ParameterizedTest(name = "[{index}] username={0}")
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    @DisplayName("帳號為必填")
    void rejectsBlankUsername(String username) {
        assertThatThrownBy(() -> new User(USER_ID, username, "Amy", "hash", Role.OWNER_STAFF, true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Username");
    }

    @ParameterizedTest(name = "[{index}] passwordHash={0}")
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    @DisplayName("密碼雜湊為必填")
    void rejectsBlankPasswordHash(String passwordHash) {
        assertThatThrownBy(() -> new User(USER_ID, "amy", "Amy", passwordHash, Role.OWNER_STAFF, true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("password hash");
    }

    @Test
    @DisplayName("角色為必填")
    void rejectsMissingRole() {
        assertThatThrownBy(() -> new User(USER_ID, "amy", "Amy", "hash", null, true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("role");
    }
}

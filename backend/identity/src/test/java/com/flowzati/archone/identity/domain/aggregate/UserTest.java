package com.flowzati.archone.identity.domain.aggregate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.identity.domain.enums.Role;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("User")
class UserTest {

    private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    @DisplayName("識別碼為必填")
    void rejectsMissingId() {
        assertThatThrownBy(() -> new User(null, "amy", "Amy", "hash", Role.OWNER_STAFF, true, Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("User ID");
    }

    @ParameterizedTest(name = "[{index}] username={0}")
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    @DisplayName("帳號為必填")
    void rejectsBlankUsername(String username) {
        assertThatThrownBy(() -> new User(USER_ID, username, "Amy", "hash", Role.OWNER_STAFF, true, Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Username");
    }

    @ParameterizedTest(name = "[{index}] passwordHash={0}")
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    @DisplayName("密碼雜湊為必填")
    void rejectsBlankPasswordHash(String passwordHash) {
        assertThatThrownBy(() -> new User(USER_ID, "amy", "Amy", passwordHash, Role.OWNER_STAFF, true, Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("password hash");
    }

    @Test
    @DisplayName("角色為必填")
    void rejectsMissingRole() {
        assertThatThrownBy(() -> new User(USER_ID, "amy", "Amy", "hash", null, true, Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("role");
    }

    @Test
    @DisplayName("貨主人員只能存取被指定的貨主，沒有指定時一個都不能存取")
    void limitsOwnerStaffToAssignedOwners() {
        UUID ownerId = IdGenerator.nextId();

        assertThat(user(Role.OWNER_STAFF, Set.of(ownerId)).accessibleOwners())
                .isEqualTo(AccessibleOwners.only(Set.of(ownerId)));
        assertThat(user(Role.OWNER_STAFF, Set.of()).accessibleOwners()).isEqualTo(AccessibleOwners.only(Set.of()));
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "OWNER_STAFF", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("其他角色不限貨主，也不能指定貨主")
    void otherRolesAreNotLimitedToOwners(Role role) {
        assertThat(user(role, Set.of()).accessibleOwners()).isEqualTo(AccessibleOwners.all());
        assertThatThrownBy(() -> user(role, Set.of(IdGenerator.nextId()))).isInstanceOf(IllegalArgumentException.class);
    }

    private static User user(Role role, Set<UUID> ownerIds) {
        return new User(USER_ID, "amy", "Amy", "hash", role, true, ownerIds);
    }
}

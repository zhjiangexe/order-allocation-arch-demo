package com.flowzati.archone.foundation.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.foundation.error.BusinessAccessDeniedException;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("可存取的貨主")
class AccessibleOwnersTest {

    private static final UUID OWNER_A = new UUID(0, 1);
    private static final UUID OWNER_B = new UUID(0, 2);

    @Test
    @DisplayName("不限貨主時可存取任何貨主，指定貨主後只剩那一個")
    void unrestrictedAccessCoversEveryOwner() {
        assertThatCode(() -> AccessibleOwners.all().requireAccess(OWNER_B)).doesNotThrowAnyException();
        assertThat(AccessibleOwners.all().narrowTo(null)).isEqualTo(AccessibleOwners.all());
        assertThat(AccessibleOwners.all().narrowTo(OWNER_A)).isEqualTo(AccessibleOwners.only(Set.of(OWNER_A)));
    }

    @Test
    @DisplayName("只能指定清單內的貨主")
    void rejectsOwnerOutsideTheList() {
        AccessibleOwners owners = AccessibleOwners.only(Set.of(OWNER_A));

        assertThat(owners.narrowTo(null)).isEqualTo(owners);
        assertThat(owners.narrowTo(OWNER_A)).isEqualTo(owners);
        assertThatThrownBy(() -> owners.narrowTo(OWNER_B)).isInstanceOf(BusinessAccessDeniedException.class);
        assertThatThrownBy(() -> owners.requireAccess(OWNER_B)).isInstanceOf(BusinessAccessDeniedException.class);
    }

    @Test
    @DisplayName("空清單代表一個貨主都不能存取，不是不限貨主")
    void emptyListGrantsNothing() {
        AccessibleOwners none = AccessibleOwners.only(Set.of());

        assertThat(none.unrestricted()).isFalse();
        assertThat(none.includes(OWNER_A)).isFalse();
        assertThat(none.narrowTo(null)).isEqualTo(none);
    }
}

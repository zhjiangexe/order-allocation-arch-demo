package com.flowzati.archone.bootstrap.security;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.identity.domain.aggregate.User;
import com.flowzati.archone.logisticsdata.application.usecase.ListFacilitiesForOwnerUsecase;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** 以登入的使用者回答可存取的範圍；沒有登入的使用者時失敗，不當成不限貨主。 */
@Component
class LoginUserAccess implements CurrentUserAccess {

    private final ListFacilitiesForOwnerUsecase listFacilitiesForOwnerUsecase;

    LoginUserAccess(ListFacilitiesForOwnerUsecase listFacilitiesForOwnerUsecase) {
        this.listFacilitiesForOwnerUsecase = listFacilitiesForOwnerUsecase;
    }

    @Override
    public Optional<UUID> userId() {
        return Optional.of(currentUser().getId());
    }

    @Override
    public AccessibleOwners accessibleOwners() {
        return currentUser().accessibleOwners();
    }

    private static User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser loginUser)) {
            throw new IllegalStateException("Owner access requires a logged-in user");
        }
        return loginUser.user();
    }

    @Override
    public boolean canAccessFacility(UUID facilityId) {
        AccessibleOwners owners = accessibleOwners();
        return owners.unrestricted()
                || owners.ownerIds().stream()
                        .flatMap(ownerId -> listFacilitiesForOwnerUsecase.listByOwner(ownerId).stream())
                        .anyMatch(facility -> facility.getId().equals(facilityId));
    }
}

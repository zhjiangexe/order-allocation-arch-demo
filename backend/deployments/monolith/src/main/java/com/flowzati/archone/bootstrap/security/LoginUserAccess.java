package com.flowzati.archone.bootstrap.security;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.logisticsdata.application.usecase.ListFacilitiesForOwnerUsecase;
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
    public AccessibleOwners accessibleOwners() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser loginUser)) {
            throw new IllegalStateException("Owner access requires a logged-in user");
        }
        return loginUser.user().accessibleOwners();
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

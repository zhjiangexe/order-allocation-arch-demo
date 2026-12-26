package com.flowzati.archone.bootstrap.microservice;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.access.CurrentUserAccess;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** This deployment currently assembles event-driven services without Temporal workers. */
@Configuration(proxyBeanMethods = false)
public class MicroserviceModeConfiguration {
    public MicroserviceModeConfiguration(@Value("${archone.fulfillment.orchestration-mode:events}") String mode) {
        if (!"events".equals(mode)) {
            throw new IllegalStateException(
                    "Microservice deployment currently requires archone.fulfillment.orchestration-mode=events");
        }
    }

    /** 微服務部署沒有登入，無法分辨使用者，因此不限制貨主；也因此不得對外開放。 */
    @Bean
    CurrentUserAccess unrestrictedUserAccess() {
        return new CurrentUserAccess() {
            @Override
            public Optional<UUID> userId() {
                return Optional.empty();
            }

            @Override
            public AccessibleOwners accessibleOwners() {
                return AccessibleOwners.all();
            }

            @Override
            public boolean canAccessFacility(UUID facilityId) {
                return true;
            }
        };
    }
}

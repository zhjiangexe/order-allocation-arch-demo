package com.flowzati.archone.inbound.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.LocalDate;
import java.util.UUID;

/** {@code putawayId} 由呼叫端產生；重送不會重複上架。 */
public record ConfirmPutawayCommand(
        UUID inboundOrderId,
        UUID arrivalId,
        AccessibleOwners owners,
        UUID userId,
        UUID putawayId,
        String skuCode,
        UUID locationId,
        LocalDate inDate,
        LocalDate expiryDate,
        int quantity,
        String overageReason) {}

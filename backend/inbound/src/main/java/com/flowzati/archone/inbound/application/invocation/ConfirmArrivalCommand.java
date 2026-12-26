package com.flowzati.archone.inbound.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

/** {@code arrivalId} 由呼叫端產生；重送不會多記一車。 */
public record ConfirmArrivalCommand(UUID inboundOrderId, UUID arrivalId, AccessibleOwners owners, UUID userId) {}

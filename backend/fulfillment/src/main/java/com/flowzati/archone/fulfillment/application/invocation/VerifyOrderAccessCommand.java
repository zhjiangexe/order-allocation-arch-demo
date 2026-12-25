package com.flowzati.archone.fulfillment.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

public record VerifyOrderAccessCommand(UUID orderId, AccessibleOwners owners) {}

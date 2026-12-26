package com.flowzati.archone.inbound.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

public record UpdateInboundOrderNoteCommand(UUID inboundOrderId, AccessibleOwners owners, UUID userId, String note) {}

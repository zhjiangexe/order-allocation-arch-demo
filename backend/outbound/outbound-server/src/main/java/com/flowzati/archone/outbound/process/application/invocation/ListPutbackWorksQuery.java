package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

public record ListPutbackWorksQuery(UUID facilityId, AccessibleOwners owners) {}

package com.flowzati.archone.fulfillment.application.result;

import com.flowzati.archone.fulfillment.application.enums.CancellationRecordType;
import java.time.Instant;
import java.util.UUID;

public record CancellationRecordView(CancellationRecordType type, Instant at, UUID userId, String reason) {}

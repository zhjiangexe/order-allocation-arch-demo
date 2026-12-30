package com.flowzati.archone.ordering.application.result;

import com.flowzati.archone.ordering.domain.enums.OrderRecordType;
import java.time.Instant;
import java.util.UUID;

/** @param userId 操作的人；系統自動執行時為 {@code null} */
public record OrderRecordView(OrderRecordType type, Instant at, UUID userId) {}

package com.flowzati.archone.ordering.api.query;

import java.time.Instant;
import java.util.UUID;

/** @param userId 操作的人；系統自動執行時為 {@code null} */
public record OrderRecordQueryView(String type, Instant at, UUID userId) {}

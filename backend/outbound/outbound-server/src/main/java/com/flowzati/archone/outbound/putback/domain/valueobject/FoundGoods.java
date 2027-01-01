package com.flowzati.archone.outbound.putback.domain.valueobject;

import java.util.UUID;

/** @param reason 找到的比揀走的少時一定要填；數量相符時為 {@code null} */
public record FoundGoods(UUID pickTaskId, int quantity, String reason) {}

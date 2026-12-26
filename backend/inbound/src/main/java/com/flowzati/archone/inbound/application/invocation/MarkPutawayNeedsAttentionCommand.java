package com.flowzati.archone.inbound.application.invocation;

import java.time.Instant;
import java.util.UUID;

/** @param startedAtOrBefore 在這個時間以前就開始等庫存增加的，才算超過期限 */
public record MarkPutawayNeedsAttentionCommand(UUID putawayId, Instant startedAtOrBefore) {}

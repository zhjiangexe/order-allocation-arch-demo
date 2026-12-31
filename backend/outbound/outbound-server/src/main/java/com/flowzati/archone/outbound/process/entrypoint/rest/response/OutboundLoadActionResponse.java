package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import java.util.UUID;

/** @param changed 這次有沒有真的改變；重送同一件事時為 {@code false} */
public record OutboundLoadActionResponse(UUID loadId, boolean changed) {}

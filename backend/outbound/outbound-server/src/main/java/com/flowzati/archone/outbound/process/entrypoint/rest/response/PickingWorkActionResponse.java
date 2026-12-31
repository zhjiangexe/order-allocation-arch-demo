package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import java.util.UUID;

/** @param changed 這次呼叫是否改變了揀貨工作；重送或本來就是這個狀態時為 {@code false} */
public record PickingWorkActionResponse(UUID pickingWorkId, boolean changed) {}

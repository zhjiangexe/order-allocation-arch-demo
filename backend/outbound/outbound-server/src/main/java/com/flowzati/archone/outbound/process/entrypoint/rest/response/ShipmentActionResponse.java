package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import java.util.UUID;

/** @param changed 這次呼叫是否改變了出貨單；重送或本來就是這個狀態時為 {@code false} */
public record ShipmentActionResponse(UUID shipmentId, boolean changed) {}

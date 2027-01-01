package com.flowzati.archone.outbound.picking.application.invocation;

import java.util.UUID;

/** @param pickTaskId 缺貨的那一筆揀貨 */
public record MarkPickShortageWaitingCommand(UUID pickTaskId) {

    public MarkPickShortageWaitingCommand {
        if (pickTaskId == null) {
            throw new IllegalArgumentException("Marking a shortage requires a pick task");
        }
    }
}

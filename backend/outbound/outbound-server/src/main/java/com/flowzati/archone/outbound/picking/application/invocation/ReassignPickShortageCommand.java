package com.flowzati.archone.outbound.picking.application.invocation;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** @param pickTaskId 缺貨的那一筆揀貨 */
public record ReassignPickShortageCommand(UUID pickTaskId, List<Pick> picks) {

    public ReassignPickShortageCommand {
        if (pickTaskId == null || picks == null || picks.isEmpty()) {
            throw new IllegalArgumentException("Reassignment requires a pick task and at least one location");
        }
        picks = List.copyOf(picks);
    }

    public record Pick(UUID locationId, int quantity, LocalDate expiryDate, boolean mixedExpiry) {}
}

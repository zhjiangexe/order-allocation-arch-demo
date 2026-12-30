package com.flowzati.archone.outbound.shipment.domain.enums;

/** Outbound 對單次 Shipment cancellation command 的受理結果。 */
public enum CancelShipmentStatus {
    ACCEPTED,
    ALREADY_ACCEPTED,
    REJECTED
}

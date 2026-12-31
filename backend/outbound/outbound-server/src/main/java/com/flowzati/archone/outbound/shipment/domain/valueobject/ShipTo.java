package com.flowzati.archone.outbound.shipment.domain.valueobject;

/** 收件資料；出貨單建立時從訂單記下，箱號標籤印的就是這一份。 */
public record ShipTo(String zone, String address) {
    public ShipTo {
        if (zone == null || zone.isBlank() || address == null || address.isBlank()) {
            throw new IllegalArgumentException("Ship-to zone and address are required");
        }
    }
}

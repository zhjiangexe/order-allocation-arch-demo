package com.flowzati.archone.outbound.api.shipment;

import java.time.Instant;

public record OutboundShipmentRecordView(String type, Instant at) {}

package com.flowzati.archone.outbound.shipment.application.result;

import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import java.time.Instant;

public record ShipmentRecordView(ShipmentRecordType type, Instant at) {}

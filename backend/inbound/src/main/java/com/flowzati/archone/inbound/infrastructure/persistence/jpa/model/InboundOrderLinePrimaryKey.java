package com.flowzati.archone.inbound.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.UUID;

@Embeddable
public record InboundOrderLinePrimaryKey(
        @Column(name = "inbound_order_id", nullable = false) UUID inboundOrderId,
        @Column(name = "line_no", nullable = false) int lineNo)
        implements Serializable {}

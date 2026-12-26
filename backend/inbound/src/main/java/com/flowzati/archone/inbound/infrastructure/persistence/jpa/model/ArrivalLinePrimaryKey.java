package com.flowzati.archone.inbound.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.UUID;

@Embeddable
public record ArrivalLinePrimaryKey(
        @Column(name = "arrival_id", nullable = false) UUID arrivalId,
        @Column(name = "line_no", nullable = false) int lineNo)
        implements Serializable {}

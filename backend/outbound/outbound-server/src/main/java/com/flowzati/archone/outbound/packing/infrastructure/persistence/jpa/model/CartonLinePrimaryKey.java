package com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.UUID;

@Embeddable
public record CartonLinePrimaryKey(
        @Column(name = "carton_id", nullable = false) UUID cartonId,
        @Column(name = "sku_code", nullable = false) String skuCode)
        implements Serializable {}

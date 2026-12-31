package com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.UUID;

@Entity
@Table(
        name = "carriers",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uq_carriers_code",
                        columnNames = {"code"}))
public class CarrierEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(name = "weight_required", nullable = false)
    private boolean weightRequired;

    @Column(name = "shared_tracking_no_allowed", nullable = false)
    private boolean sharedTrackingNoAllowed;

    @Column(nullable = false)
    private boolean disabled;

    protected CarrierEntity() {}

    public CarrierEntity(
            UUID id,
            String code,
            String name,
            boolean weightRequired,
            boolean sharedTrackingNoAllowed,
            boolean disabled) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.weightRequired = weightRequired;
        this.sharedTrackingNoAllowed = sharedTrackingNoAllowed;
        this.disabled = disabled;
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public boolean isWeightRequired() {
        return weightRequired;
    }

    public boolean isSharedTrackingNoAllowed() {
        return sharedTrackingNoAllowed;
    }

    public boolean isDisabled() {
        return disabled;
    }
}

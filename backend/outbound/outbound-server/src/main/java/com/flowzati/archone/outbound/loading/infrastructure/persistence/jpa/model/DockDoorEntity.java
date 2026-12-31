package com.flowzati.archone.outbound.loading.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "outbound_dock_doors")
public class DockDoorEntity {

    @Id
    private UUID id;

    @Column(name = "facility_id", nullable = false, updatable = false)
    private UUID facilityId;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private boolean disabled;

    protected DockDoorEntity() {}

    public DockDoorEntity(UUID id, UUID facilityId, String code, String name, boolean disabled) {
        this.id = id;
        this.facilityId = facilityId;
        this.code = code;
        this.name = name;
        this.disabled = disabled;
    }

    public UUID getId() {
        return id;
    }

    public UUID getFacilityId() {
        return facilityId;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public boolean isDisabled() {
        return disabled;
    }
}

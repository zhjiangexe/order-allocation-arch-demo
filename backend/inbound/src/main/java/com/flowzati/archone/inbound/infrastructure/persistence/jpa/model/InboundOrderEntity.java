package com.flowzati.archone.inbound.infrastructure.persistence.jpa.model;

import com.flowzati.archone.inbound.domain.enums.InboundOrderStatus;
import com.flowzati.archone.inbound.domain.enums.ReceivingClosureType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;

/** 讀取子資料要在交易內；{@code InboundOrderStoreAdapter} 是唯一的入口。 */
@Entity
@Table(name = "inbound_orders")
public class InboundOrderEntity {

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "facility_id", nullable = false)
    private UUID facilityId;

    @Column(name = "external_order_no", nullable = false)
    private String externalOrderNo;

    @Column(name = "expected_arrival_date", nullable = false)
    private LocalDate expectedArrivalDate;

    /** 由入庫單推算後寫入，只供查詢；讀回入庫單時不使用。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private InboundOrderStatus status;

    @Column(name = "note")
    private String note;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by")
    private UUID cancelledBy;

    @Column(name = "cancellation_reason")
    private String cancellationReason;

    @Column(name = "receiving_closed_at")
    private Instant receivingClosedAt;

    @Column(name = "receiving_closed_by")
    private UUID receivingClosedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "receiving_closure_type")
    private ReceivingClosureType receivingClosureType;

    @Column(name = "receiving_closure_reason")
    private String receivingClosureReason;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "inbound_order_id", insertable = false, updatable = false)
    @OrderBy("id.lineNo ASC")
    @BatchSize(size = 100)
    private List<InboundOrderLineEntity> lines;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "inbound_order_id", nullable = false)
    @OrderBy("sequence ASC")
    @BatchSize(size = 100)
    private List<ArrivalEntity> arrivals;

    protected InboundOrderEntity() {}

    public InboundOrderEntity(
            UUID id,
            UUID ownerId,
            UUID facilityId,
            String externalOrderNo,
            LocalDate expectedArrivalDate,
            InboundOrderStatus status,
            String note,
            Instant createdAt,
            UUID createdBy,
            Instant cancelledAt,
            UUID cancelledBy,
            String cancellationReason,
            Instant receivingClosedAt,
            UUID receivingClosedBy,
            ReceivingClosureType receivingClosureType,
            String receivingClosureReason,
            List<InboundOrderLineEntity> lines,
            List<ArrivalEntity> arrivals) {
        this.id = id;
        this.ownerId = ownerId;
        this.facilityId = facilityId;
        this.externalOrderNo = externalOrderNo;
        this.expectedArrivalDate = expectedArrivalDate;
        this.status = status;
        this.note = note;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
        this.cancelledAt = cancelledAt;
        this.cancelledBy = cancelledBy;
        this.cancellationReason = cancellationReason;
        this.receivingClosedAt = receivingClosedAt;
        this.receivingClosedBy = receivingClosedBy;
        this.receivingClosureType = receivingClosureType;
        this.receivingClosureReason = receivingClosureReason;
        this.lines = lines;
        this.arrivals = arrivals;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public UUID getFacilityId() {
        return facilityId;
    }

    public String getExternalOrderNo() {
        return externalOrderNo;
    }

    public LocalDate getExpectedArrivalDate() {
        return expectedArrivalDate;
    }

    public String getNote() {
        return note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public UUID getCancelledBy() {
        return cancelledBy;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public Instant getReceivingClosedAt() {
        return receivingClosedAt;
    }

    public UUID getReceivingClosedBy() {
        return receivingClosedBy;
    }

    public ReceivingClosureType getReceivingClosureType() {
        return receivingClosureType;
    }

    public String getReceivingClosureReason() {
        return receivingClosureReason;
    }

    public List<InboundOrderLineEntity> getLines() {
        return lines;
    }

    public List<ArrivalEntity> getArrivals() {
        return arrivals;
    }
}

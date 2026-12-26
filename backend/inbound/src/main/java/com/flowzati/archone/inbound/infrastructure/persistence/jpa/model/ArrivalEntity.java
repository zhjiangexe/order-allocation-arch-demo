package com.flowzati.archone.inbound.infrastructure.persistence.jpa.model;

import com.flowzati.archone.inbound.domain.enums.ArrivalStatus;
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
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "inbound_arrivals")
public class ArrivalEntity {

    @Id
    private UUID id;

    @Column(name = "sequence", nullable = false)
    private int sequence;

    /** 由到倉紀錄推算後寫入，只供查詢；讀回時不使用。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private ArrivalStatus status;

    @Column(name = "arrived_at", nullable = false)
    private Instant arrivedAt;

    @Column(name = "arrived_by")
    private UUID arrivedBy;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Column(name = "withdrawn_by")
    private UUID withdrawnBy;

    @Column(name = "inspected_at")
    private Instant inspectedAt;

    @Column(name = "inspected_by")
    private UUID inspectedBy;

    @Column(name = "putaway_closed_at")
    private Instant putawayClosedAt;

    @Column(name = "putaway_closed_by")
    private UUID putawayClosedBy;

    @Column(name = "putaway_closure_reason")
    private String putawayClosureReason;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "arrival_id", insertable = false, updatable = false)
    @OrderBy("id.lineNo ASC")
    @BatchSize(size = 100)
    private List<ArrivalLineEntity> lines;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "arrival_id", nullable = false)
    @OrderBy("putAwayAt ASC, id ASC")
    @BatchSize(size = 100)
    private List<PutawayEntity> putaways;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "arrival_id", nullable = false)
    @OrderBy("adjustedAt ASC, id ASC")
    @BatchSize(size = 100)
    private List<QuantityAdjustmentEntity> adjustments;

    protected ArrivalEntity() {}

    public ArrivalEntity(
            UUID id,
            int sequence,
            ArrivalStatus status,
            Instant arrivedAt,
            UUID arrivedBy,
            Instant withdrawnAt,
            UUID withdrawnBy,
            Instant inspectedAt,
            UUID inspectedBy,
            Instant putawayClosedAt,
            UUID putawayClosedBy,
            String putawayClosureReason,
            List<ArrivalLineEntity> lines,
            List<PutawayEntity> putaways,
            List<QuantityAdjustmentEntity> adjustments) {
        this.id = id;
        this.sequence = sequence;
        this.status = status;
        this.arrivedAt = arrivedAt;
        this.arrivedBy = arrivedBy;
        this.withdrawnAt = withdrawnAt;
        this.withdrawnBy = withdrawnBy;
        this.inspectedAt = inspectedAt;
        this.inspectedBy = inspectedBy;
        this.putawayClosedAt = putawayClosedAt;
        this.putawayClosedBy = putawayClosedBy;
        this.putawayClosureReason = putawayClosureReason;
        this.lines = lines;
        this.putaways = putaways;
        this.adjustments = adjustments;
    }

    public UUID getId() {
        return id;
    }

    public int getSequence() {
        return sequence;
    }

    public Instant getArrivedAt() {
        return arrivedAt;
    }

    public UUID getArrivedBy() {
        return arrivedBy;
    }

    public Instant getWithdrawnAt() {
        return withdrawnAt;
    }

    public UUID getWithdrawnBy() {
        return withdrawnBy;
    }

    public Instant getInspectedAt() {
        return inspectedAt;
    }

    public UUID getInspectedBy() {
        return inspectedBy;
    }

    public Instant getPutawayClosedAt() {
        return putawayClosedAt;
    }

    public UUID getPutawayClosedBy() {
        return putawayClosedBy;
    }

    public String getPutawayClosureReason() {
        return putawayClosureReason;
    }

    public List<ArrivalLineEntity> getLines() {
        return lines;
    }

    public List<PutawayEntity> getPutaways() {
        return putaways;
    }

    public List<QuantityAdjustmentEntity> getAdjustments() {
        return adjustments;
    }
}

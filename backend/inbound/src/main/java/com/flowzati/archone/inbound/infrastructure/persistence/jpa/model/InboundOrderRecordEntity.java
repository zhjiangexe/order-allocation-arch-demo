package com.flowzati.archone.inbound.infrastructure.persistence.jpa.model;

import com.flowzati.archone.inbound.domain.enums.InboundRecordType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Immutable;

/** 只新增；資料庫也會擋下修改與刪除。 */
@Entity
@Immutable
@Table(name = "inbound_order_records")
public class InboundOrderRecordEntity {

    /** 遞增編號，同一時間發生的多筆仍分得出先後。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "inbound_order_id", nullable = false)
    private UUID inboundOrderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private InboundRecordType type;

    @Column(name = "arrival_id")
    private UUID arrivalId;

    @Column(name = "putaway_id")
    private UUID putawayId;

    @Column(name = "reason")
    private String reason;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "recorded_by")
    private UUID recordedBy;

    /** {@code updatable = false}：外鍵隨新增一起寫入，不再補一次修改，否則會被資料庫擋下。 */
    @OneToMany(cascade = CascadeType.PERSIST)
    @JoinColumn(name = "record_id", nullable = false, updatable = false)
    @OrderBy("id ASC")
    @BatchSize(size = 100)
    private List<InboundOrderRecordChangeEntity> changes;

    protected InboundOrderRecordEntity() {}

    public InboundOrderRecordEntity(
            UUID inboundOrderId,
            InboundRecordType type,
            UUID arrivalId,
            UUID putawayId,
            String reason,
            Instant recordedAt,
            UUID recordedBy,
            List<InboundOrderRecordChangeEntity> changes) {
        this.inboundOrderId = inboundOrderId;
        this.type = type;
        this.arrivalId = arrivalId;
        this.putawayId = putawayId;
        this.reason = reason;
        this.recordedAt = recordedAt;
        this.recordedBy = recordedBy;
        this.changes = changes;
    }

    public InboundRecordType getType() {
        return type;
    }

    public UUID getArrivalId() {
        return arrivalId;
    }

    public UUID getPutawayId() {
        return putawayId;
    }

    public String getReason() {
        return reason;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public UUID getRecordedBy() {
        return recordedBy;
    }

    public List<InboundOrderRecordChangeEntity> getChanges() {
        return changes;
    }
}

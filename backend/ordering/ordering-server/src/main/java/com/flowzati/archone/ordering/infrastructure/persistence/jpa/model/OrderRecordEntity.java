package com.flowzati.archone.ordering.infrastructure.persistence.jpa.model;

import com.flowzati.archone.ordering.domain.enums.OrderRecordType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** 只能新增；資料庫拒絕修改與刪除。 */
@Entity
@Table(name = "order_records")
public class OrderRecordEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 32)
    private OrderRecordType type;

    @Column(name = "cancellation_request_id", updatable = false)
    private UUID cancellationRequestId;

    /** 由資料庫在寫入當下填入，各模組的紀錄才能依真實先後合併。 */
    @Column(name = "recorded_at", nullable = false, insertable = false, updatable = false)
    private Instant recordedAt;

    @Column(name = "recorded_by", updatable = false)
    private UUID recordedBy;

    protected OrderRecordEntity() {}

    public OrderRecordEntity(UUID orderId, OrderRecordType type, UUID cancellationRequestId, UUID recordedBy) {
        this.orderId = orderId;
        this.type = type;
        this.cancellationRequestId = cancellationRequestId;
        this.recordedBy = recordedBy;
    }

    public OrderRecordType getType() {
        return type;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public UUID getRecordedBy() {
        return recordedBy;
    }
}

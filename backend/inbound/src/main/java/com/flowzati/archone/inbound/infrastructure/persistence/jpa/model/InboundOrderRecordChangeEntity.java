package com.flowzati.archone.inbound.infrastructure.persistence.jpa.model;

import com.flowzati.archone.inbound.domain.enums.RecordedField;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "inbound_order_record_changes")
public class InboundOrderRecordChangeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "field", nullable = false)
    private RecordedField field;

    @Column(name = "sku_code")
    private String skuCode;

    @Column(name = "value_before")
    private String valueBefore;

    @Column(name = "value_after")
    private String valueAfter;

    protected InboundOrderRecordChangeEntity() {}

    public InboundOrderRecordChangeEntity(RecordedField field, String skuCode, String valueBefore, String valueAfter) {
        this.field = field;
        this.skuCode = skuCode;
        this.valueBefore = valueBefore;
        this.valueAfter = valueAfter;
    }

    public RecordedField getField() {
        return field;
    }

    public String getSkuCode() {
        return skuCode;
    }

    public String getValueBefore() {
        return valueBefore;
    }

    public String getValueAfter() {
        return valueAfter;
    }
}

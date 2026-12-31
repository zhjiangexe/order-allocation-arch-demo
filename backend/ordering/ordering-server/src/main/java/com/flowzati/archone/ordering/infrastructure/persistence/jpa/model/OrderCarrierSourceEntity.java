package com.flowzati.archone.ordering.infrastructure.persistence.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Logistics data 發布給 Ordering 的唯讀 view {@code order_carrier_sources} 的一列：一家新訂單可以指定的物流商。
 *
 * <p>Ordering 不直接讀物流商資料表；view 只列沒有停用的，因此「查得到」就是「可以指定」。
 */
@Entity
@Immutable
@Table(name = "order_carrier_sources")
public class OrderCarrierSourceEntity {

    @Id
    @Column(name = "carrier_id")
    private UUID carrierId;

    protected OrderCarrierSourceEntity() {}

    public UUID getCarrierId() {
        return carrierId;
    }
}

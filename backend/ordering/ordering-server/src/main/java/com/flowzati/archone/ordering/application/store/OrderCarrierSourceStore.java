package com.flowzati.archone.ordering.application.store;

import java.util.UUID;

/** Logistics data 提供給 Ordering 的唯讀來源：新訂單可以指定哪些物流商。 */
public interface OrderCarrierSourceStore {

    /** 物流商存在而且沒有停用。 */
    boolean isAvailable(UUID carrierId);
}

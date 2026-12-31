package com.flowzati.archone.logisticsdata.domain.aggregate;

import com.flowzati.archone.logisticsdata.domain.valueobject.CarrierDetails;
import java.util.UUID;

/**
 * 物流商：把貨從倉庫送到收件人手上的公司。
 *
 * <p>訂單指定由哪一家送，倉庫照做，系統不替訂單挑物流商。這裡只記包裝時要遵守的兩項規定
 * （重量是否必填、多箱能不能共用物流單號），不記運費、時效或服務範圍。
 */
public class Carrier {

    private final UUID id;
    private final CarrierDetails details;

    public Carrier(UUID id, CarrierDetails details) {
        if (id == null || details == null) {
            throw new IllegalArgumentException("Carrier ID and details are required");
        }
        this.id = id;
        this.details = details;
    }

    public UUID getId() {
        return id;
    }

    public CarrierDetails getDetails() {
        return details;
    }
}

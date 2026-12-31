package com.flowzati.archone.logisticsdata.domain.valueobject;

/**
 * 物流商可以修改的內容。
 *
 * @param weightRequired 這家物流商要求每一箱都要有重量
 * @param sharedTrackingNoAllowed 同一張出貨單的多個箱子可以用同一個物流單號
 * @param disabled 停用後新訂單不能再指定；已經指定的訂單不受影響
 */
public record CarrierDetails(
        String code, String name, boolean weightRequired, boolean sharedTrackingNoAllowed, boolean disabled) {

    public CarrierDetails {
        if (code == null || code.isBlank() || name == null || name.isBlank()) {
            throw new IllegalArgumentException("Carrier code and name are required");
        }
    }
}

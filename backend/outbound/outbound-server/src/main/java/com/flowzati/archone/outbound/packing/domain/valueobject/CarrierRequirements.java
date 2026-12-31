package com.flowzati.archone.outbound.packing.domain.valueobject;

/**
 * 物流商對箱子的要求。
 *
 * @param weightRequired 每一箱都要有重量
 * @param sharedTrackingNoAllowed 同一張出貨單的多個箱子可以共用一個物流單號
 */
public record CarrierRequirements(boolean weightRequired, boolean sharedTrackingNoAllowed) {

    /** 自己的車與貨主自取：沒有物流商，也就沒有要求。 */
    public static final CarrierRequirements NONE = new CarrierRequirements(false, true);
}

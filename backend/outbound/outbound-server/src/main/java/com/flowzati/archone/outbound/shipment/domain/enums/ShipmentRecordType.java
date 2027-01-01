package com.flowzati.archone.outbound.shipment.domain.enums;

public enum ShipmentRecordType {
    CREATED,
    RELEASED,
    /** 收回還沒開始揀的單，回到待放行。 */
    UNRELEASED,
    /** 調到佇列最前面。 */
    EXPEDITED,
    PICKING_STARTED,
    /** 還沒揀完的工作換人接手。 */
    PICKING_TAKEN_OVER,
    /** 揀貨時有貨在儲位上找不到。 */
    PICK_NOT_FOUND,
    /** 揀貨時有貨壞掉不能出。 */
    PICK_DAMAGED,
    /** 缺貨，先停下來等補貨；{@code reason} 記的是已揀的貨放在哪裡。 */
    PICKING_PAUSED,
    /** 補到貨，接著揀。 */
    PICKING_RESUMED,
    PICKED,
    PACKING_STARTED,
    PACKED,
    STAGED,
    HANDED_OVER,
    /** 已經拿了貨才取消：現場停下，等人找到貨。 */
    CANCELLATION_STARTED,
    GOODS_FOUND,
    CANCELLED,
    CANCELLATION_REJECTED,
    /** 取消的單拿走的貨都放回儲位了，放不回去的也都回報了。 */
    GOODS_PUT_BACK,
    /** 貨主同意照出不夠新鮮的貨；是哪些貨另外記在同意清單。 */
    SHORT_DATED_ACCEPTED
}

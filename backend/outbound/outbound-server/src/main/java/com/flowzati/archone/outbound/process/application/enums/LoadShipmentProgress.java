package com.flowzati.archone.outbound.process.application.enums;

/** 班車上的一張出貨單走到哪裡；門口指的是這班車現在的門口。 */
public enum LoadShipmentProgress {
    NOT_PACKED,
    /** 包好了，還有箱子沒到門口。 */
    NOT_AT_DOOR,
    /** 整張單的箱子都到門口；不用集貨的單包好就算。 */
    AT_DOOR,
    /** 整張單的箱子都在車上。 */
    LOADED,
    /** 訂單取消了，但是有箱子在門口或車上，要拿走。 */
    CANCELLED
}

package com.flowzati.archone.outbound.shipment.domain.enums;

/** 這張出貨單的貨怎麼離開倉庫；由訂單指定，出貨單建立時記下。 */
public enum DeliveryMethod {
    /** 交給物流商；出貨單同時記下哪一家。 */
    CARRIER,
    /** 倉庫自己的車送。 */
    OWN_FLEET,
    /** 貨主自己來倉庫取貨。 */
    OWNER_PICKUP
}

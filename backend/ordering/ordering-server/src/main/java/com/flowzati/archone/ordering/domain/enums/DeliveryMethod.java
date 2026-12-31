package com.flowzati.archone.ordering.domain.enums;

/** 這張訂單的貨怎麼離開倉庫；由訂單指定，倉庫照做。 */
public enum DeliveryMethod {
    /** 交給物流商；訂單同時指定哪一家。 */
    CARRIER,
    /** 倉庫自己的車送。 */
    OWN_FLEET,
    /** 貨主自己來倉庫取貨。 */
    OWNER_PICKUP
}

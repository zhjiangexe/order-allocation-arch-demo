package com.flowzati.archone.outbound.shipment.domain.enums;

/** Outbound 內部的 Shipment 作業狀態。 */
public enum ShipmentStatus {
    /** 庫存已保留，等人放行。 */
    CREATED,
    /** 放行後發現貨不夠，等待補貨並重新保留。 */
    WAITING_FOR_STOCK,
    /** 已放行；儲位決定後才會有揀貨工作。 */
    RELEASED,
    PICKING,
    PICKED,
    PACKING,
    PACKED,
    /** 整張單的箱子都到門口，等著上車。 */
    STAGED,
    HANDED_OVER_TO_CARRIER,
    CANCELLING,
    CANCELLED
}

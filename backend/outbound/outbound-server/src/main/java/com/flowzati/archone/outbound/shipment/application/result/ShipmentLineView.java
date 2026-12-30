package com.flowzati.archone.outbound.shipment.application.result;

import com.flowzati.archone.outbound.picking.application.result.PickTaskView;
import java.util.UUID;

/** 出貨單要出的一筆商品；儲位見 {@link PickTaskView}。 */
public record ShipmentLineView(UUID orderLineId, UUID moveId, String skuCode, int quantity) {}

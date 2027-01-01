package com.flowzati.archone.outbound.shipment.application.invocation;

import com.flowzati.archone.outbound.shipment.domain.valueobject.PickedGoods;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 完成一張已在取消中的 Shipment 的停止作業。
 *
 * @param pickedGoods 已經從儲位拿走、要等放回的貨；一筆都沒拿時是空的
 */
public record CompleteShipmentCancellationCommand(UUID shipmentId, Instant completedAt, List<PickedGoods> pickedGoods) {

    public CompleteShipmentCancellationCommand {
        if (shipmentId == null) {
            throw new IllegalArgumentException("Shipment ID is required");
        }
        if (completedAt == null) {
            throw new IllegalArgumentException("Cancellation completion time is required");
        }
        pickedGoods = List.copyOf(pickedGoods);
    }
}

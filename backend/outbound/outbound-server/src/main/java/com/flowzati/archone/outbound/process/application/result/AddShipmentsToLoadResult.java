package com.flowzati.archone.outbound.process.application.result;

import java.util.List;
import java.util.UUID;

/**
 * @param addedShipmentIds 現在在這班車上的
 * @param skippedShipmentIds 選到但沒有加入：送出前已經排到別班車、取消或交運
 */
public record AddShipmentsToLoadResult(List<UUID> addedShipmentIds, List<UUID> skippedShipmentIds) {

    public AddShipmentsToLoadResult {
        addedShipmentIds = List.copyOf(addedShipmentIds);
        skippedShipmentIds = List.copyOf(skippedShipmentIds);
    }
}

package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.process.application.result.LoadDepartureResult;
import com.flowzati.archone.outbound.process.application.result.ShipmentLoadingProblems;
import java.util.List;
import java.util.UUID;

/**
 * @param completed 完成了；{@code false} 代表有問題，班車維持原樣
 * @param shipments 有問題的出貨單，全部列出
 */
public record LoadDepartureResponse(boolean completed, List<BlockedShipmentResponse> shipments) {

    public static LoadDepartureResponse from(LoadDepartureResult result) {
        return new LoadDepartureResponse(
                result.completed(),
                result.shipments().stream().map(BlockedShipmentResponse::from).toList());
    }

    public record BlockedShipmentResponse(
            UUID shipmentId, String externalOrderNo, List<LoadingProblemResponse> problems) {

        static BlockedShipmentResponse from(ShipmentLoadingProblems shipment) {
            return new BlockedShipmentResponse(
                    shipment.shipmentId(),
                    shipment.externalOrderNo(),
                    shipment.problems().stream()
                            .map(LoadingProblemResponse::from)
                            .toList());
        }
    }
}

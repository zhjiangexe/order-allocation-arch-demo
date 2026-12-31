package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.process.application.result.LoadCartonResult;
import java.util.List;
import java.util.UUID;

/**
 * @param loaded 這一箱在車上；{@code false} 代表這張單有問題，不能搬上車
 * @param sequenceNo 第幾箱
 * @param cartonCount 這張單共幾箱
 * @param cartonsLoaded 這張單已經有幾箱在車上
 * @param problems 這張單的所有問題，一次列出
 */
public record LoadCartonResponse(
        String cartonNo,
        boolean loaded,
        UUID shipmentId,
        String externalOrderNo,
        int sequenceNo,
        int cartonCount,
        int cartonsLoaded,
        List<LoadingProblemResponse> problems) {

    public static LoadCartonResponse from(LoadCartonResult result) {
        return new LoadCartonResponse(
                result.cartonNo(),
                result.loaded(),
                result.shipmentId(),
                result.externalOrderNo(),
                result.sequenceNo(),
                result.cartonCount(),
                result.cartonsLoaded(),
                result.problems().stream().map(LoadingProblemResponse::from).toList());
    }
}

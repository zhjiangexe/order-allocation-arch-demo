package com.flowzati.archone.outbound.process.application.result;

import java.util.List;
import java.util.UUID;

/**
 * 掃一箱上車的結果。
 *
 * @param loaded 這一箱在車上；{@code false} 代表這張單有問題，不能搬上車
 * @param sequenceNo 第幾箱
 * @param cartonCount 這張單共幾箱
 * @param cartonsLoaded 這張單已經有幾箱在車上
 * @param problems 這張單的所有問題，一次列出；沒有問題時是空的
 */
public record LoadCartonResult(
        String cartonNo,
        boolean loaded,
        UUID shipmentId,
        String externalOrderNo,
        int sequenceNo,
        int cartonCount,
        int cartonsLoaded,
        List<LoadingProblem> problems) {

    public LoadCartonResult {
        problems = List.copyOf(problems);
    }
}

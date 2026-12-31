package com.flowzati.archone.outbound.process.application.result;

import java.util.List;

/**
 * 停止加箱或確認交接的結果。
 *
 * @param completed 完成了；{@code false} 代表有問題，班車維持原樣
 * @param shipments 有問題的出貨單，全部列出；完成時是空的
 */
public record LoadDepartureResult(boolean completed, List<ShipmentLoadingProblems> shipments) {

    public LoadDepartureResult {
        shipments = List.copyOf(shipments);
    }

    public static LoadDepartureResult done() {
        return new LoadDepartureResult(true, List.of());
    }

    public static LoadDepartureResult blockedBy(List<ShipmentLoadingProblems> shipments) {
        return new LoadDepartureResult(false, shipments);
    }
}

package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.process.application.result.LoadingProblem;
import java.time.LocalDate;

/**
 * @param type {@code CANCELLED}、{@code NOT_PACKED}、{@code QUANTITY_MISMATCH}、{@code EXPIRED}、{@code SHORT_DATED}、
 *     {@code TRACKING_NO_DUPLICATED}、{@code CARTONS_NOT_AT_DOOR} 或 {@code CARTONS_NOT_LOADED}
 * @param requiredExpiryDate 今天出貨的話，效期至少要到哪一天；只有 {@code SHORT_DATED} 有值
 * @param expected 應該有幾件或幾箱；只有數量與箱數的問題有值
 * @param actual 實際有幾件或幾箱；只有數量與箱數的問題有值
 */
public record LoadingProblemResponse(
        String type,
        String skuCode,
        Integer expected,
        Integer actual,
        LocalDate expiryDate,
        LocalDate requiredExpiryDate,
        String trackingNo) {

    public static LoadingProblemResponse from(LoadingProblem problem) {
        return new LoadingProblemResponse(
                problem.type().name(),
                problem.skuCode(),
                problem.expected(),
                problem.actual(),
                problem.expiryDate(),
                problem.requiredExpiryDate(),
                problem.trackingNo());
    }
}

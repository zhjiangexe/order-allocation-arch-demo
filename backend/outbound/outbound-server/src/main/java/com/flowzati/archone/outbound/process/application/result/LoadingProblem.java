package com.flowzati.archone.outbound.process.application.result;

import com.flowzati.archone.outbound.process.application.enums.LoadingProblemType;
import java.time.LocalDate;

/**
 * 一張單不能上車或交接的一個原因。
 *
 * @param skuCode 數量不符、過期或不夠新鮮的商品；其他問題為 {@code null}
 * @param expected 應該有幾件或幾箱；只有數量與箱數的問題有值
 * @param actual 實際有幾件或幾箱；只有數量與箱數的問題有值
 * @param expiryDate 過期或不夠新鮮的商品的效期；其他問題為 {@code null}
 * @param requiredExpiryDate 不夠新鮮的商品，今天出貨的話效期至少要到哪一天；其他問題為 {@code null}
 * @param trackingNo 重複的物流單號；其他問題為 {@code null}
 */
public record LoadingProblem(
        LoadingProblemType type,
        String skuCode,
        Integer expected,
        Integer actual,
        LocalDate expiryDate,
        LocalDate requiredExpiryDate,
        String trackingNo) {

    public static LoadingProblem of(LoadingProblemType type) {
        return new LoadingProblem(type, null, null, null, null, null, null);
    }

    public static LoadingProblem quantityMismatch(String skuCode, int picked, int packed) {
        return new LoadingProblem(LoadingProblemType.QUANTITY_MISMATCH, skuCode, picked, packed, null, null, null);
    }

    public static LoadingProblem expired(String skuCode, LocalDate expiryDate) {
        return new LoadingProblem(LoadingProblemType.EXPIRED, skuCode, null, null, expiryDate, null, null);
    }

    public static LoadingProblem shortDated(ShortDatedGoods goods) {
        return new LoadingProblem(
                LoadingProblemType.SHORT_DATED,
                goods.skuCode(),
                null,
                null,
                goods.expiryDate(),
                goods.requiredExpiryDate(),
                null);
    }

    public static LoadingProblem trackingNoDuplicated(String trackingNo) {
        return new LoadingProblem(LoadingProblemType.TRACKING_NO_DUPLICATED, null, null, null, null, null, trackingNo);
    }

    /** @param type {@code CARTONS_NOT_AT_DOOR} 或 {@code CARTONS_NOT_LOADED} */
    public static LoadingProblem cartonsMissing(LoadingProblemType type, int expected, int actual) {
        return new LoadingProblem(type, null, expected, actual, null, null, null);
    }
}

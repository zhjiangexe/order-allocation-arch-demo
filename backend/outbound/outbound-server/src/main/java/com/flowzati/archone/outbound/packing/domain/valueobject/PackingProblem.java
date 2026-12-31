package com.flowzati.archone.outbound.packing.domain.valueobject;

import com.flowzati.archone.outbound.packing.domain.enums.PackingProblemType;

/**
 * 完成包裝前要解決的一個問題。
 *
 * @param skuCode 數量不符的商品；其他問題為 {@code null}
 * @param pickedQuantity 揀到的數量；只有數量不符時有值
 * @param packedQuantity 已經裝箱的數量；只有數量不符時有值
 * @param cartonNo 沒有重量的箱子；其他問題為 {@code null}
 * @param trackingNo 用在不只一箱的物流單號；其他問題為 {@code null}
 */
public record PackingProblem(
        PackingProblemType type,
        String skuCode,
        Integer pickedQuantity,
        Integer packedQuantity,
        String cartonNo,
        String trackingNo) {

    public static PackingProblem quantityMismatch(String skuCode, int pickedQuantity, int packedQuantity) {
        return new PackingProblem(
                PackingProblemType.QUANTITY_MISMATCH, skuCode, pickedQuantity, packedQuantity, null, null);
    }

    public static PackingProblem weightMissing(String cartonNo) {
        return new PackingProblem(PackingProblemType.WEIGHT_MISSING, null, null, null, cartonNo, null);
    }

    public static PackingProblem trackingNoShared(String trackingNo) {
        return new PackingProblem(PackingProblemType.TRACKING_NO_SHARED, null, null, null, null, trackingNo);
    }
}

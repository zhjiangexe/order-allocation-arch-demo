package com.flowzati.archone.inventory.movement.domain.policy;

import java.time.Duration;

/**
 * 數到的結果和帳上差多少時，要由另一個人確認。
 *
 * @param differenceLimit 一次差幾件以內可以自己確認；商品另有設定時用商品的
 * @param rollingLimit 同一個人在 {@code rollingPeriod} 內自己確認的合計上限，避免分好幾次少報
 */
public record RecountConfirmationPolicy(int differenceLimit, int rollingLimit, Duration rollingPeriod) {

    public RecountConfirmationPolicy {
        if (differenceLimit < 0 || rollingLimit < 0 || rollingPeriod == null || !rollingPeriod.isPositive()) {
            throw new IllegalArgumentException("Recount limits cannot be negative and need a period");
        }
    }

    /**
     * @param productLimit 商品自己的門檻；沒有設定時為 {@code null}
     * @param alreadySelfConfirmed 這個人在期間內自己確認過的合計
     */
    public boolean needsAnotherPerson(int difference, Integer productLimit, int alreadySelfConfirmed) {
        if (difference == 0) {
            return false;
        }
        return difference > (productLimit == null ? differenceLimit : productLimit)
                || Math.addExact(alreadySelfConfirmed, difference) > rollingLimit;
    }
}

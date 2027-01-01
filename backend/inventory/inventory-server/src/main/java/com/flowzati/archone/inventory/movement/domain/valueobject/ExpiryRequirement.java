package com.flowzati.archone.inventory.movement.domain.valueobject;

import java.time.LocalDate;

/**
 * 一筆出貨要求的貨要多新鮮，建立時固定。
 *
 * @param minRemainingDays 出貨時至少還要剩幾天才到期
 * @param minExpiryDate 照出貨期限算出來的最早效期
 */
public record ExpiryRequirement(int minRemainingDays, LocalDate minExpiryDate) {

    public ExpiryRequirement {
        if (minRemainingDays < 0 || minExpiryDate == null) {
            throw new IllegalArgumentException("Expiry requirement needs non-negative days and the earliest expiry");
        }
    }

    public static ExpiryRequirement of(int minRemainingDays, LocalDate dispatchDate) {
        return new ExpiryRequirement(minRemainingDays, dispatchDate.plusDays(minRemainingDays));
    }

    /** 今天可以拿的最早效期；過了出貨期限才出的單，從今天往後算。 */
    public LocalDate earliestAcceptableOn(LocalDate today) {
        LocalDate fromToday = today.plusDays(minRemainingDays);
        return fromToday.isAfter(minExpiryDate) ? fromToday : minExpiryDate;
    }
}

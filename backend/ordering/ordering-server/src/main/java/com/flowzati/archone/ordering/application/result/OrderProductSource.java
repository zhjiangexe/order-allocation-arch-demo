package com.flowzati.archone.ordering.application.result;

/**
 * 收單時要用到的商品設定。
 *
 * @param minRemainingDays 出貨時至少還要剩幾天才到期；沒有效期的商品是 0
 */
public record OrderProductSource(String skuCode, boolean hasExpiryDate, int minRemainingDays) {}

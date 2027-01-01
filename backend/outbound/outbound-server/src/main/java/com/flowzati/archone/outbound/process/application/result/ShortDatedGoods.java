package com.flowzati.archone.outbound.process.application.result;

import java.time.LocalDate;

/**
 * 一張單已經揀好、但現在出貨不夠新鮮的貨；已過期的不在內。
 *
 * @param requiredExpiryDate 今天出貨的話，效期至少要到哪一天
 */
public record ShortDatedGoods(String skuCode, int quantity, LocalDate expiryDate, LocalDate requiredExpiryDate) {}

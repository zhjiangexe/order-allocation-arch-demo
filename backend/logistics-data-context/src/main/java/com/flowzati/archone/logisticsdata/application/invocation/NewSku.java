package com.flowzati.archone.logisticsdata.application.invocation;

/**
 * 要新增的規格。
 *
 * @param barcode 沒有條碼時為 {@code null}
 */
public record NewSku(String skuCode, String specName, int weightGram, String barcode) {}

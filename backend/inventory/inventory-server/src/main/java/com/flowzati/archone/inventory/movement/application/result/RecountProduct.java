package com.flowzati.archone.inventory.movement.application.result;

/**
 * 複查要用的商品設定。
 *
 * @param differenceLimit 商品自己的門檻；沒有設定時為 {@code null}，用系統預設
 */
public record RecountProduct(boolean hasExpiryDate, Integer differenceLimit) {}

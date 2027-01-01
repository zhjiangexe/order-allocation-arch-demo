package com.flowzati.archone.inventory.movement.infrastructure.configuration;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 複查時什麼情況要由另一個人確認；整個系統一份，商品可以另外設定差幾件。
 *
 * @param differenceLimit 一次差幾件以內可以自己確認
 * @param rollingLimit 同一個人在 {@code rollingPeriod} 內自己確認的合計上限
 */
@ConfigurationProperties("archone.inventory.recount")
public record StockRecountProperties(
        @DefaultValue("5") int differenceLimit,
        @DefaultValue("20") int rollingLimit,
        @DefaultValue("7d") Duration rollingPeriod) {}

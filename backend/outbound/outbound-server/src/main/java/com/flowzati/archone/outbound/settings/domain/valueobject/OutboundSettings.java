package com.flowzati.archone.outbound.settings.domain.valueobject;

/**
 * 一座倉庫的出貨設定。放行時記到出貨單上，之後修改只影響新放行的單。
 *
 * @param stagingRequired 包裝完成後要不要先把箱子集中到門口；關閉時包裝完成就直接算已集貨
 */
public record OutboundSettings(boolean stagingRequired) {

    /** 還沒有人改過設定的倉庫使用的內容。 */
    public static OutboundSettings defaults() {
        return new OutboundSettings(true);
    }
}

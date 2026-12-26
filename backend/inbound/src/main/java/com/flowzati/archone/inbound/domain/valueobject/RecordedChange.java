package com.flowzati.archone.inbound.domain.valueobject;

import com.flowzati.archone.inbound.domain.enums.RecordedField;

/**
 * 一項內容的改前與改後。
 *
 * @param skuCode 只有商品數量才有值
 * @param before {@code null} 代表原本沒有內容
 * @param after {@code null} 代表改成沒有內容
 */
public record RecordedChange(RecordedField field, String skuCode, String before, String after) {

    public RecordedChange {
        if (field == null) {
            throw new IllegalArgumentException("Recorded change requires a field");
        }
    }
}

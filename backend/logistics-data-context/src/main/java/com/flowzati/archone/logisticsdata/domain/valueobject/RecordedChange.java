package com.flowzati.archone.logisticsdata.domain.valueobject;

import com.flowzati.archone.logisticsdata.domain.enums.RecordedField;

/**
 * 一項內容的改前與改後。
 *
 * @param before 原本沒有內容時為 {@code null}
 * @param after 改成沒有內容時為 {@code null}
 */
public record RecordedChange(RecordedField field, String before, String after) {

    public RecordedChange {
        if (field == null || (before == null && after == null)) {
            throw new IllegalArgumentException("Recorded change requires a field and a value before or after");
        }
    }
}

package com.flowzati.archone.logisticsdata.domain.valueobject;

import com.flowzati.archone.logisticsdata.domain.enums.RecordedField;

/**
 * 一項內容的改前與改後。
 *
 * @param before 新增時為 {@code null}
 */
public record RecordedChange(RecordedField field, String before, String after) {

    public RecordedChange {
        if (field == null || after == null) {
            throw new IllegalArgumentException("Recorded change requires a field and its new value");
        }
    }
}

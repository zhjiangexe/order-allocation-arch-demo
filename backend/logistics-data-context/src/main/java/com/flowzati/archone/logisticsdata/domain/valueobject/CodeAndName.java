package com.flowzati.archone.logisticsdata.domain.valueobject;

/** 倉庫可以修改的內容。 */
public record CodeAndName(String code, String name) {

    public CodeAndName {
        if (code == null || code.isBlank() || name == null || name.isBlank()) {
            throw new IllegalArgumentException("Code and name are required");
        }
    }
}

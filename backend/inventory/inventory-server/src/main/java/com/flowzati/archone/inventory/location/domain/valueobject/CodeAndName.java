package com.flowzati.archone.inventory.location.domain.valueobject;

/** 儲位可以修改的內容。 */
public record CodeAndName(String code, String name) {

    public CodeAndName {
        if (code == null || code.isBlank() || name == null || name.isBlank()) {
            throw new IllegalArgumentException("Code and name are required");
        }
    }
}

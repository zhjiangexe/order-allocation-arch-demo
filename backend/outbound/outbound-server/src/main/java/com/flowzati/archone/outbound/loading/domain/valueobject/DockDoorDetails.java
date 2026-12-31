package com.flowzati.archone.outbound.loading.domain.valueobject;

/**
 * 門口可以修改的內容。
 *
 * @param code 貼在門口的條碼就是這個代碼，同一座倉庫不能重複
 * @param disabled 停用後新的班車不能再使用
 */
public record DockDoorDetails(String code, String name, boolean disabled) {

    public DockDoorDetails {
        if (code == null || code.isBlank() || name == null || name.isBlank()) {
            throw new IllegalArgumentException("Dock door code and name are required");
        }
    }
}

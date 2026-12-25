package com.flowzati.archone.identity.domain.enums;

/** User 的身分類別，決定能使用哪些功能；能存取哪些 Owner 是另一件事。 */
public enum Role {
    /** 3PL 自己的作業人員，可存取所有 Owner。 */
    WAREHOUSE_STAFF,
    /** 貨主公司的人員，只能存取指定的 Owner。 */
    OWNER_STAFF,
    /** 查找系統問題的人員，可查看所有 Owner，但不能執行業務操作。 */
    SYSTEM_SUPPORT
}

package com.flowzati.archone.logisticsdata.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum CatalogErrorCode implements ErrorCode {
    PRODUCT_NOT_FOUND("CATALOG_PRODUCT_NOT_FOUND"),
    SKU_NOT_FOUND("CATALOG_SKU_NOT_FOUND"),
    PRODUCT_CODE_EXISTS("CATALOG_PRODUCT_CODE_EXISTS"),
    SKU_CODE_EXISTS("CATALOG_SKU_CODE_EXISTS"),
    /** 同一個貨主的另一個規格已經用了這個條碼，或這個條碼跟另一個規格的編碼相同；現場掃到時會分不出是哪一個。 */
    SKU_BARCODE_EXISTS("CATALOG_SKU_BARCODE_EXISTS"),
    /** 已經上架過的商品，不能再改是否有效期。 */
    EXPIRY_SETTING_IN_USE("CATALOG_EXPIRY_SETTING_IN_USE"),
    OWNER_NOT_FOUND("CATALOG_OWNER_NOT_FOUND"),
    OWNER_CODE_EXISTS("CATALOG_OWNER_CODE_EXISTS"),
    FACILITY_NOT_FOUND("CATALOG_FACILITY_NOT_FOUND"),
    FACILITY_CODE_EXISTS("CATALOG_FACILITY_CODE_EXISTS"),
    /** 還沒有儲位的倉庫不能收貨與出貨，因此不能分配給貨主。 */
    FACILITY_HAS_NO_LOCATION("CATALOG_FACILITY_HAS_NO_LOCATION"),
    /** 貨主在這座倉庫已經有訂單或入庫單，不能取消使用。 */
    FACILITY_IN_USE("CATALOG_FACILITY_IN_USE"),
    CARRIER_NOT_FOUND("CATALOG_CARRIER_NOT_FOUND"),
    CARRIER_CODE_EXISTS("CATALOG_CARRIER_CODE_EXISTS");

    private final String value;

    CatalogErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}

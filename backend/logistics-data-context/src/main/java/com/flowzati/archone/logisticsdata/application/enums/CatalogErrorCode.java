package com.flowzati.archone.logisticsdata.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum CatalogErrorCode implements ErrorCode {
    PRODUCT_NOT_FOUND("CATALOG_PRODUCT_NOT_FOUND"),
    SKU_NOT_FOUND("CATALOG_SKU_NOT_FOUND"),
    PRODUCT_CODE_EXISTS("CATALOG_PRODUCT_CODE_EXISTS"),
    SKU_CODE_EXISTS("CATALOG_SKU_CODE_EXISTS"),
    /** 已經上架過的商品，不能再改是否有效期。 */
    EXPIRY_SETTING_IN_USE("CATALOG_EXPIRY_SETTING_IN_USE");

    private final String value;

    CatalogErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}

package com.flowzati.archone.outbound.putback.domain.enums;

public enum PutbackRecordType {
    FOUND,
    PUT_BACK,
    /** 放不回儲位，例如搬回來才發現壞了；數量繼續占住，等複查。 */
    UNRETURNED
}

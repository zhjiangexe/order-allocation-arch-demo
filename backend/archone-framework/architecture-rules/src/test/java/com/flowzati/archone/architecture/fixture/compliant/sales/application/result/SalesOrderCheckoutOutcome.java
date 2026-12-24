package com.flowzati.archone.architecture.fixture.compliant.sales.application.result;

/** 「二選一」的結果：interface 只由 record 實作，仍然是不可變資料（BC-59）。 */
public sealed interface SalesOrderCheckoutOutcome {
    record Accepted(String orderId) implements SalesOrderCheckoutOutcome {}

    record Rejected(String reason) implements SalesOrderCheckoutOutcome {}
}

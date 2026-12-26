package com.flowzati.archone.inbound.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.inbound.application.enums.InboundOrderFilter;

/**
 * @param externalOrderNo 貨主單號包含的文字；{@code null} 表示不限
 * @param filter {@code null} 表示不限
 */
public record ListInboundOrdersQuery(
        AccessibleOwners owners, String externalOrderNo, InboundOrderFilter filter, int limit) {}

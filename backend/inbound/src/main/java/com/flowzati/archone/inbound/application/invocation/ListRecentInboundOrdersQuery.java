package com.flowzati.archone.inbound.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;

/** @param externalOrderNo 貨主單號；{@code null} 表示不限 */
public record ListRecentInboundOrdersQuery(AccessibleOwners owners, String externalOrderNo, int limit) {}

package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.constraints.Size;

/** @param receiverName 簽收的司機或取貨人；自己的車與貨主自取一定要填 */
public record HandOverLoadRequest(@Size(max = 64) String receiverName) {}

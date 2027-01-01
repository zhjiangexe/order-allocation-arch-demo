package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.constraints.Size;

/** @param holdingPlace 已揀的貨放在哪裡；一件都沒拿到時可以不填 */
public record PausePickingRequest(@Size(max = 128) String holdingPlace) {}

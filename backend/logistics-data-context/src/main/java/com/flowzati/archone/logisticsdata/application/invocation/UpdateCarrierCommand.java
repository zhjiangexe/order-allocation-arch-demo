package com.flowzati.archone.logisticsdata.application.invocation;

import com.flowzati.archone.logisticsdata.domain.valueobject.CarrierDetails;
import java.util.UUID;

/** @param userId 操作的人；沒有登入功能的部署為 {@code null} */
public record UpdateCarrierCommand(UUID carrierId, UUID userId, CarrierDetails details, String reason) {}

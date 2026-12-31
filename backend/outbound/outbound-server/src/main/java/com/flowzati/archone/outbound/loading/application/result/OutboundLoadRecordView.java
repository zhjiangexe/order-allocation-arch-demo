package com.flowzati.archone.outbound.loading.application.result;

import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadRecordType;
import java.time.Instant;
import java.util.UUID;

/**
 * 班車的一筆操作紀錄。
 *
 * @param dockDoorCodeBefore 改之前的門口；只有改班車時有
 * @param plannedDepartureAtBefore 改之前的預計離開時間；只有改班車時有
 * @param externalOrderNo 加入或移出的是哪張單；其他動作為 {@code null}
 * @param receiverName 簽收的司機或取貨人；只有交接時有
 * @param userId 操作的人；沒有登入功能的部署為 {@code null}
 */
public record OutboundLoadRecordView(
        OutboundLoadRecordType type,
        Instant at,
        String dockDoorCodeBefore,
        Instant plannedDepartureAtBefore,
        String dockDoorCode,
        Instant plannedDepartureAt,
        String externalOrderNo,
        UUID userId,
        String reason,
        String receiverName) {}

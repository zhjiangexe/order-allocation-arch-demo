package com.flowzati.archone.outbound.packing.application.result;

import com.flowzati.archone.outbound.packing.domain.enums.CartonRecordType;
import java.time.Instant;
import java.util.UUID;

/**
 * 箱子的一筆異動紀錄。
 *
 * @param dockDoorCodeBefore 改之前在哪個門口；只有 {@code STAGED} 有意義
 * @param dockDoorCode 這件事之後在哪個門口；還沒集貨為 {@code null}
 * @param userId 操作的人；系統做的為 {@code null}
 */
public record CartonRecordView(
        CartonRecordType type,
        Instant at,
        String trackingNoBefore,
        Integer weightGramsBefore,
        String trackingNo,
        Integer weightGrams,
        String dockDoorCodeBefore,
        String dockDoorCode,
        UUID userId,
        String reason) {}

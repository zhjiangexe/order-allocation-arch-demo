package com.flowzati.archone.outbound.packing.domain.valueobject;

import com.flowzati.archone.outbound.packing.domain.enums.CartonRecordType;
import java.util.UUID;

/**
 * 箱子上發生過的一件事，只新增、不修改。
 *
 * @param trackingNoBefore 改之前的物流單號；只有改物流單號或重量時有意義
 * @param weightGramsBefore 改之前的重量；只有改物流單號或重量時有意義
 * @param trackingNo 這件事之後的物流單號
 * @param weightGrams 這件事之後的重量
 * @param dockDoorIdBefore 改之前在哪個門口；只有放到門口時有意義，第一次放為 {@code null}
 * @param dockDoorId 這件事之後在哪個門口；還沒集貨為 {@code null}
 * @param loadId 上了或搬下哪班車；其他動作為 {@code null}
 * @param userId 操作的人；系統做的為 {@code null}
 * @param reason 為什麼這樣做；移除與搬下車一定要填
 */
public record CartonRecord(
        UUID cartonId,
        CartonRecordType type,
        String trackingNoBefore,
        Integer weightGramsBefore,
        String trackingNo,
        Integer weightGrams,
        UUID dockDoorIdBefore,
        UUID dockDoorId,
        UUID loadId,
        UUID userId,
        String reason) {

    private static final int MAX_REASON_LENGTH = 512;

    public CartonRecord {
        if (cartonId == null || type == null) {
            throw new IllegalArgumentException("Carton record requires a carton and a type");
        }
        boolean reasonRequired = type == CartonRecordType.REMOVED || type == CartonRecordType.UNLOADED;
        if (reasonRequired && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A reason is required to remove or unload a carton");
        }
        if ((type == CartonRecordType.LOADED || type == CartonRecordType.UNLOADED) != (loadId != null)) {
            throw new IllegalArgumentException("Only loading or unloading a carton records a load");
        }
        if (type == CartonRecordType.STAGED && dockDoorId == null) {
            throw new IllegalArgumentException("A staged carton requires a dock door");
        }
        if (reason != null && reason.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("Reason must not exceed " + MAX_REASON_LENGTH + " characters");
        }
    }
}

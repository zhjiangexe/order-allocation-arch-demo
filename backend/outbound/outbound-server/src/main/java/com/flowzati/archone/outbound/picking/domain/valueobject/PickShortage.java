package com.flowzati.archone.outbound.picking.domain.valueobject;

import com.flowzati.archone.outbound.picking.domain.enums.PickShortageReason;
import com.flowzati.archone.outbound.picking.domain.enums.PickShortageStatus;

/** 一筆揀貨缺貨的原因，以及缺的數量現在怎麼辦。 */
public record PickShortage(PickShortageReason reason, PickShortageStatus status) {

    public PickShortage {
        if (reason == null || status == null) {
            throw new IllegalArgumentException("Pick shortage requires a reason and a status");
        }
    }

    public static PickShortage reported(PickShortageReason reason) {
        return new PickShortage(reason, PickShortageStatus.FINDING);
    }

    /** 缺的數量還沒有著落。 */
    public boolean isOpen() {
        return status != PickShortageStatus.REASSIGNED;
    }

    public PickShortage reassigned() {
        return new PickShortage(reason, PickShortageStatus.REASSIGNED);
    }

    public PickShortage waitingForStock() {
        return new PickShortage(reason, PickShortageStatus.WAITING_FOR_STOCK);
    }
}

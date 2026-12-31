package com.flowzati.archone.outbound.loading.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.loading.application.enums.DockDoorErrorCode;
import com.flowzati.archone.outbound.loading.application.enums.OutboundLoadErrorCode;
import com.flowzati.archone.outbound.loading.application.invocation.ChangeOutboundLoadCommand;
import com.flowzati.archone.outbound.loading.application.store.DockDoorStore;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadRecordStore;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.DockDoor;
import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import com.flowzati.archone.outbound.loading.domain.valueobject.OutboundLoadDetails;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 班車換門口或改時間，要寫原因。已經放到舊門口的箱子位置不變，要搬到新門口再掃一次。 */
@Service
public class ChangeOutboundLoadUsecase {

    private final OutboundLoadStore outboundLoadStore;
    private final OutboundLoadRecordStore outboundLoadRecordStore;
    private final DockDoorStore dockDoorStore;

    public ChangeOutboundLoadUsecase(
            OutboundLoadStore outboundLoadStore,
            OutboundLoadRecordStore outboundLoadRecordStore,
            DockDoorStore dockDoorStore) {
        this.outboundLoadStore = outboundLoadStore;
        this.outboundLoadRecordStore = outboundLoadRecordStore;
        this.dockDoorStore = dockDoorStore;
    }

    /** @return 是否真的改了；內容相同時為 {@code false}，也不留紀錄 */
    @Transactional
    public boolean handle(ChangeOutboundLoadCommand command) {
        OutboundLoad load = outboundLoadStore
                .findByIdForUpdate(command.facilityId(), command.loadId())
                .orElseThrow(() -> new NotFoundException(
                        OutboundLoadErrorCode.NOT_FOUND, "Outbound load not found: " + command.loadId()));
        OutboundLoadDetails before = load.details();
        UUID dockDoorId = command.details().dockDoorId();
        if (!before.dockDoorId().equals(dockDoorId)) {
            requireUsable(command.facilityId(), dockDoorId);
        }
        if (!load.change(command.details())) {
            return false;
        }
        outboundLoadStore.save(load);
        outboundLoadRecordStore.save(
                load.changedRecord(before, command.reason(), command.changedAt(), command.userId()));
        return true;
    }

    private void requireUsable(UUID facilityId, UUID dockDoorId) {
        DockDoor dockDoor = dockDoorStore
                .findById(facilityId, dockDoorId)
                .orElseThrow(
                        () -> new NotFoundException(DockDoorErrorCode.NOT_FOUND, "Dock door not found: " + dockDoorId));
        if (dockDoor.details().disabled()) {
            throw new ApplicationConflictException(
                    OutboundLoadErrorCode.DOCK_DOOR_DISABLED,
                    "Dock door is disabled: " + dockDoor.details().code());
        }
    }
}

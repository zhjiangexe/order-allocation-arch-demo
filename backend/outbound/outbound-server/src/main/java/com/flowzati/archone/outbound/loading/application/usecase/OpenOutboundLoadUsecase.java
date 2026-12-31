package com.flowzati.archone.outbound.loading.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.loading.application.enums.DockDoorErrorCode;
import com.flowzati.archone.outbound.loading.application.enums.OutboundLoadErrorCode;
import com.flowzati.archone.outbound.loading.application.invocation.OpenOutboundLoadCommand;
import com.flowzati.archone.outbound.loading.application.store.DockDoorStore;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadRecordStore;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.DockDoor;
import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 開一班車；停用的門口不能用。停用的物流商仍然可以，因為停用前收下的訂單還是要出貨。 */
@Service
public class OpenOutboundLoadUsecase {

    private final OutboundLoadStore outboundLoadStore;
    private final OutboundLoadRecordStore outboundLoadRecordStore;
    private final DockDoorStore dockDoorStore;

    public OpenOutboundLoadUsecase(
            OutboundLoadStore outboundLoadStore,
            OutboundLoadRecordStore outboundLoadRecordStore,
            DockDoorStore dockDoorStore) {
        this.outboundLoadStore = outboundLoadStore;
        this.outboundLoadRecordStore = outboundLoadRecordStore;
        this.dockDoorStore = dockDoorStore;
    }

    /** @return 是否由這次呼叫開車；同一個 ID 重送時為 {@code false} */
    @Transactional
    public boolean handle(OpenOutboundLoadCommand command) {
        if (outboundLoadStore.findById(command.facilityId(), command.loadId()).isPresent()) {
            return false;
        }
        DockDoor dockDoor = dockDoorStore
                .findById(command.facilityId(), command.details().dockDoorId())
                .orElseThrow(() -> new NotFoundException(
                        DockDoorErrorCode.NOT_FOUND,
                        "Dock door not found: " + command.details().dockDoorId()));
        if (dockDoor.details().disabled()) {
            throw new ApplicationConflictException(
                    OutboundLoadErrorCode.DOCK_DOOR_DISABLED,
                    "Dock door is disabled: " + dockDoor.details().code());
        }
        OutboundLoad load = new OutboundLoad(
                command.loadId(),
                command.facilityId(),
                command.deliveryMethod(),
                command.carrierId(),
                command.details(),
                List.of(),
                command.openedAt(),
                command.userId());
        outboundLoadStore.create(load);
        outboundLoadRecordStore.save(load.openedRecord());
        return true;
    }
}

package com.flowzati.archone.outbound.loading.application.usecase;

import com.flowzati.archone.foundation.error.AlreadyExistsException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.loading.application.enums.DockDoorErrorCode;
import com.flowzati.archone.outbound.loading.application.invocation.UpdateDockDoorCommand;
import com.flowzati.archone.outbound.loading.application.store.DockDoorRecordStore;
import com.flowzati.archone.outbound.loading.application.store.DockDoorStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.DockDoor;
import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UpdateDockDoorUsecase {

    private final DockDoorStore dockDoorStore;
    private final DockDoorRecordStore dockDoorRecordStore;
    private final BusinessClock clock;

    public UpdateDockDoorUsecase(
            DockDoorStore dockDoorStore, DockDoorRecordStore dockDoorRecordStore, BusinessClock clock) {
        this.dockDoorStore = dockDoorStore;
        this.dockDoorRecordStore = dockDoorRecordStore;
        this.clock = clock;
    }

    /** 停用與重新啟用也是一次修改。內容都沒有改變時不新增紀錄。 */
    @Transactional
    public DockDoor update(UpdateDockDoorCommand command) {
        DockDoor before = dockDoorStore
                .findByIdForUpdate(command.facilityId(), command.dockDoorId())
                .orElseThrow(() -> new NotFoundException(
                        DockDoorErrorCode.NOT_FOUND, "Dock door not found: " + command.dockDoorId()));
        if (command.details().equals(before.details())) {
            return before;
        }
        String code = command.details().code();
        dockDoorStore
                .findByCode(command.facilityId(), code)
                .filter(other -> !other.id().equals(before.id()))
                .ifPresent(other -> {
                    throw new AlreadyExistsException(
                            DockDoorErrorCode.CODE_EXISTS, "Dock door code already exists: " + code);
                });
        DockDoor after = new DockDoor(before.id(), before.facilityId(), command.details());
        dockDoorStore.save(after);
        dockDoorRecordStore.save(new DockDoorRecord(
                after.id(), before.details(), after.details(), command.reason(), clock.instant(), command.userId()));
        return after;
    }
}

package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.error.AlreadyExistsException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.invocation.UpdateOwnerCommand;
import com.flowzati.archone.logisticsdata.application.store.FacilityStore;
import com.flowzati.archone.logisticsdata.application.store.OwnerRecordStore;
import com.flowzati.archone.logisticsdata.application.store.OwnerStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Facility;
import com.flowzati.archone.logisticsdata.domain.aggregate.Owner;
import com.flowzati.archone.logisticsdata.domain.valueobject.OwnerDetails;
import com.flowzati.archone.logisticsdata.domain.valueobject.OwnerRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UpdateOwnerUsecase {

    private final OwnerStore ownerStore;
    private final FacilityStore facilityStore;
    private final OwnerRecordStore ownerRecordStore;
    private final BusinessClock clock;

    public UpdateOwnerUsecase(
            OwnerStore ownerStore,
            FacilityStore facilityStore,
            OwnerRecordStore ownerRecordStore,
            BusinessClock clock) {
        this.ownerStore = ownerStore;
        this.facilityStore = facilityStore;
        this.ownerRecordStore = ownerRecordStore;
        this.clock = clock;
    }

    /** 內容都沒有改變時不新增紀錄。已經有訂單或入庫單的倉庫不能取消，由資料庫檢查。 */
    @Transactional
    public Owner update(UpdateOwnerCommand command) {
        Owner owner = ownerStore
                .findByIdForUpdate(command.ownerId())
                .orElseThrow(() -> new NotFoundException(
                        CatalogErrorCode.OWNER_NOT_FOUND, "Owner not found: " + command.ownerId()));
        OwnerDetails before = new OwnerDetails(
                owner.getCode(),
                owner.getName(),
                facilityStore.findByOwner(owner.getId()).stream()
                        .map(Facility::getId)
                        .toList());
        OwnerDetails after = command.details();
        if (after.equals(before)) {
            return owner;
        }
        ownerStore
                .findByCode(after.code())
                .filter(other -> !other.getId().equals(owner.getId()))
                .ifPresent(other -> {
                    throw new AlreadyExistsException(
                            CatalogErrorCode.OWNER_CODE_EXISTS, "Owner code already exists: " + after.code());
                });
        Owner updated = new Owner(owner.getId(), after.code(), after.name());
        ownerStore.save(updated);
        before.facilityIdsNotIn(after.facilityIds())
                .forEach(facilityId -> facilityStore.unassign(owner.getId(), facilityId));
        after.facilityIdsNotIn(before.facilityIds())
                .forEach(facilityId -> facilityStore.assign(owner.getId(), facilityId));
        ownerRecordStore.save(
                new OwnerRecord(owner.getId(), before, after, command.reason(), clock.instant(), command.userId()));
        return updated;
    }
}

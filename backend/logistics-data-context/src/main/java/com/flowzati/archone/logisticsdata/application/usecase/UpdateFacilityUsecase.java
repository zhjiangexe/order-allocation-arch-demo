package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.error.AlreadyExistsException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.invocation.UpdateFacilityCommand;
import com.flowzati.archone.logisticsdata.application.store.FacilityRecordStore;
import com.flowzati.archone.logisticsdata.application.store.FacilityStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Facility;
import com.flowzati.archone.logisticsdata.domain.valueobject.FacilityRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UpdateFacilityUsecase {

    private final FacilityStore facilityStore;
    private final FacilityRecordStore facilityRecordStore;
    private final BusinessClock clock;

    public UpdateFacilityUsecase(
            FacilityStore facilityStore, FacilityRecordStore facilityRecordStore, BusinessClock clock) {
        this.facilityStore = facilityStore;
        this.facilityRecordStore = facilityRecordStore;
        this.clock = clock;
    }

    /** 內容都沒有改變時不新增紀錄。 */
    @Transactional
    public Facility update(UpdateFacilityCommand command) {
        Facility before = facilityStore
                .findByIdForUpdate(command.facilityId())
                .orElseThrow(() -> new NotFoundException(
                        CatalogErrorCode.FACILITY_NOT_FOUND, "Facility not found: " + command.facilityId()));
        Facility after = new Facility(before.getId(), command.code(), command.name());
        if (after.codeAndName().equals(before.codeAndName())) {
            return before;
        }
        facilityStore
                .findByCode(command.code())
                .filter(other -> !other.getId().equals(before.getId()))
                .ifPresent(other -> {
                    throw new AlreadyExistsException(
                            CatalogErrorCode.FACILITY_CODE_EXISTS, "Facility code already exists: " + command.code());
                });
        facilityStore.save(after);
        facilityRecordStore.save(new FacilityRecord(
                after.getId(),
                before.codeAndName(),
                after.codeAndName(),
                command.reason(),
                clock.instant(),
                command.userId()));
        return after;
    }
}

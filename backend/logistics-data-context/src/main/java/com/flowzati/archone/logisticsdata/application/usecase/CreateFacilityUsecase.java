package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.error.AlreadyExistsException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.invocation.CreateFacilityCommand;
import com.flowzati.archone.logisticsdata.application.store.FacilityRecordStore;
import com.flowzati.archone.logisticsdata.application.store.FacilityStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Facility;
import com.flowzati.archone.logisticsdata.domain.valueobject.FacilityRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreateFacilityUsecase {

    private final FacilityStore facilityStore;
    private final FacilityRecordStore facilityRecordStore;
    private final BusinessClock clock;

    public CreateFacilityUsecase(
            FacilityStore facilityStore, FacilityRecordStore facilityRecordStore, BusinessClock clock) {
        this.facilityStore = facilityStore;
        this.facilityRecordStore = facilityRecordStore;
        this.clock = clock;
    }

    @Transactional
    public Facility create(CreateFacilityCommand command) {
        if (facilityStore.findByCode(command.code()).isPresent()) {
            throw new AlreadyExistsException(
                    CatalogErrorCode.FACILITY_CODE_EXISTS, "Facility code already exists: " + command.code());
        }
        Facility facility = new Facility(IdGenerator.nextId(), command.code(), command.name());
        facilityStore.save(facility);
        facilityRecordStore.save(new FacilityRecord(
                facility.getId(), null, facility.codeAndName(), null, clock.instant(), command.userId()));
        return facility;
    }
}

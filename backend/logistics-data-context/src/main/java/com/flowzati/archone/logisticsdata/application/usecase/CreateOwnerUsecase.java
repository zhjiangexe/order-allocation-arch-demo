package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.error.AlreadyExistsException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.invocation.CreateOwnerCommand;
import com.flowzati.archone.logisticsdata.application.store.FacilityStore;
import com.flowzati.archone.logisticsdata.application.store.OwnerRecordStore;
import com.flowzati.archone.logisticsdata.application.store.OwnerStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Owner;
import com.flowzati.archone.logisticsdata.domain.valueobject.OwnerDetails;
import com.flowzati.archone.logisticsdata.domain.valueobject.OwnerRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreateOwnerUsecase {

    private final OwnerStore ownerStore;
    private final FacilityStore facilityStore;
    private final OwnerRecordStore ownerRecordStore;
    private final BusinessClock clock;

    public CreateOwnerUsecase(
            OwnerStore ownerStore,
            FacilityStore facilityStore,
            OwnerRecordStore ownerRecordStore,
            BusinessClock clock) {
        this.ownerStore = ownerStore;
        this.facilityStore = facilityStore;
        this.ownerRecordStore = ownerRecordStore;
        this.clock = clock;
    }

    @Transactional
    public Owner create(CreateOwnerCommand command) {
        OwnerDetails details = command.details();
        if (ownerStore.findByCode(details.code()).isPresent()) {
            throw new AlreadyExistsException(
                    CatalogErrorCode.OWNER_CODE_EXISTS, "Owner code already exists: " + details.code());
        }
        Owner owner = new Owner(IdGenerator.nextId(), details.code(), details.name());
        ownerStore.save(owner);
        details.facilityIds().forEach(facilityId -> facilityStore.assign(owner.getId(), facilityId));
        ownerRecordStore.save(new OwnerRecord(owner.getId(), null, details, null, clock.instant(), command.userId()));
        return owner;
    }
}

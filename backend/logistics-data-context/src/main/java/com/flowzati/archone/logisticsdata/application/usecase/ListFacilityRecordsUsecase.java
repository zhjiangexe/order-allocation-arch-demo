package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.store.FacilityRecordStore;
import com.flowzati.archone.logisticsdata.application.store.FacilityStore;
import com.flowzati.archone.logisticsdata.domain.valueobject.FacilityRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ListFacilityRecordsUsecase {

    private final FacilityStore facilityStore;
    private final FacilityRecordStore facilityRecordStore;

    public ListFacilityRecordsUsecase(FacilityStore facilityStore, FacilityRecordStore facilityRecordStore) {
        this.facilityStore = facilityStore;
        this.facilityRecordStore = facilityRecordStore;
    }

    public List<FacilityRecord> listByFacility(UUID facilityId) {
        if (facilityStore.findById(facilityId).isEmpty()) {
            throw new NotFoundException(CatalogErrorCode.FACILITY_NOT_FOUND, "Facility not found: " + facilityId);
        }
        return facilityRecordStore.findByFacility(facilityId);
    }
}

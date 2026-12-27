package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.store.OwnerRecordStore;
import com.flowzati.archone.logisticsdata.application.store.OwnerStore;
import com.flowzati.archone.logisticsdata.domain.valueobject.OwnerRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ListOwnerRecordsUsecase {

    private final OwnerStore ownerStore;
    private final OwnerRecordStore ownerRecordStore;

    public ListOwnerRecordsUsecase(OwnerStore ownerStore, OwnerRecordStore ownerRecordStore) {
        this.ownerStore = ownerStore;
        this.ownerRecordStore = ownerRecordStore;
    }

    public List<OwnerRecord> listByOwner(UUID ownerId) {
        if (ownerStore.findById(ownerId).isEmpty()) {
            throw new NotFoundException(CatalogErrorCode.OWNER_NOT_FOUND, "Owner not found: " + ownerId);
        }
        return ownerRecordStore.findByOwner(ownerId);
    }
}

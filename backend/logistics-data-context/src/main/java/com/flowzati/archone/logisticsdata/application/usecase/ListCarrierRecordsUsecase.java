package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.store.CarrierRecordStore;
import com.flowzati.archone.logisticsdata.application.store.CarrierStore;
import com.flowzati.archone.logisticsdata.domain.valueobject.CarrierRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ListCarrierRecordsUsecase {

    private final CarrierStore carrierStore;
    private final CarrierRecordStore carrierRecordStore;

    public ListCarrierRecordsUsecase(CarrierStore carrierStore, CarrierRecordStore carrierRecordStore) {
        this.carrierStore = carrierStore;
        this.carrierRecordStore = carrierRecordStore;
    }

    public List<CarrierRecord> listByCarrier(UUID carrierId) {
        if (carrierStore.findById(carrierId).isEmpty()) {
            throw new NotFoundException(CatalogErrorCode.CARRIER_NOT_FOUND, "Carrier not found: " + carrierId);
        }
        return carrierRecordStore.findByCarrier(carrierId);
    }
}

package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.error.AlreadyExistsException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.invocation.CreateCarrierCommand;
import com.flowzati.archone.logisticsdata.application.store.CarrierRecordStore;
import com.flowzati.archone.logisticsdata.application.store.CarrierStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Carrier;
import com.flowzati.archone.logisticsdata.domain.valueobject.CarrierRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreateCarrierUsecase {

    private final CarrierStore carrierStore;
    private final CarrierRecordStore carrierRecordStore;
    private final BusinessClock clock;

    public CreateCarrierUsecase(CarrierStore carrierStore, CarrierRecordStore carrierRecordStore, BusinessClock clock) {
        this.carrierStore = carrierStore;
        this.carrierRecordStore = carrierRecordStore;
        this.clock = clock;
    }

    @Transactional
    public Carrier create(CreateCarrierCommand command) {
        String code = command.details().code();
        if (carrierStore.findByCode(code).isPresent()) {
            throw new AlreadyExistsException(
                    CatalogErrorCode.CARRIER_CODE_EXISTS, "Carrier code already exists: " + code);
        }
        Carrier carrier = new Carrier(IdGenerator.nextId(), command.details());
        carrierStore.save(carrier);
        carrierRecordStore.save(new CarrierRecord(
                carrier.getId(), null, carrier.getDetails(), null, clock.instant(), command.userId()));
        return carrier;
    }
}

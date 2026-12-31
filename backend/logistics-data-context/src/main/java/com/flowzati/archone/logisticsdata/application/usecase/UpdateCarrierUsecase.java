package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.error.AlreadyExistsException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.invocation.UpdateCarrierCommand;
import com.flowzati.archone.logisticsdata.application.store.CarrierRecordStore;
import com.flowzati.archone.logisticsdata.application.store.CarrierStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Carrier;
import com.flowzati.archone.logisticsdata.domain.valueobject.CarrierRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UpdateCarrierUsecase {

    private final CarrierStore carrierStore;
    private final CarrierRecordStore carrierRecordStore;
    private final BusinessClock clock;

    public UpdateCarrierUsecase(CarrierStore carrierStore, CarrierRecordStore carrierRecordStore, BusinessClock clock) {
        this.carrierStore = carrierStore;
        this.carrierRecordStore = carrierRecordStore;
        this.clock = clock;
    }

    /** 停用與重新啟用也是一次修改。內容都沒有改變時不新增紀錄。 */
    @Transactional
    public Carrier update(UpdateCarrierCommand command) {
        Carrier before = carrierStore
                .findByIdForUpdate(command.carrierId())
                .orElseThrow(() -> new NotFoundException(
                        CatalogErrorCode.CARRIER_NOT_FOUND, "Carrier not found: " + command.carrierId()));
        Carrier after = new Carrier(before.getId(), command.details());
        if (after.getDetails().equals(before.getDetails())) {
            return before;
        }
        String code = command.details().code();
        carrierStore
                .findByCode(code)
                .filter(other -> !other.getId().equals(before.getId()))
                .ifPresent(other -> {
                    throw new AlreadyExistsException(
                            CatalogErrorCode.CARRIER_CODE_EXISTS, "Carrier code already exists: " + code);
                });
        carrierStore.save(after);
        carrierRecordStore.save(new CarrierRecord(
                after.getId(),
                before.getDetails(),
                after.getDetails(),
                command.reason(),
                clock.instant(),
                command.userId()));
        return after;
    }
}

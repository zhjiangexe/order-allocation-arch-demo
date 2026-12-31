package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadRecordStore;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.process.application.enums.LoadingErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.CancelLoadCommand;
import com.flowzati.archone.outbound.process.application.service.LoadingService;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 取消沒有用到的班車，要寫原因。上面排的出貨單一起移出，之後可以排到別班車。
 *
 * <p>車上已經有箱子時不能取消，要先把那些單移出。
 */
@Service
public class CancelLoadUsecase {

    private final LoadingService loadingService;
    private final OutboundLoadStore outboundLoadStore;
    private final OutboundLoadRecordStore outboundLoadRecordStore;
    private final CartonStore cartonStore;

    public CancelLoadUsecase(
            LoadingService loadingService,
            OutboundLoadStore outboundLoadStore,
            OutboundLoadRecordStore outboundLoadRecordStore,
            CartonStore cartonStore) {
        this.loadingService = loadingService;
        this.outboundLoadStore = outboundLoadStore;
        this.outboundLoadRecordStore = outboundLoadRecordStore;
        this.cartonStore = cartonStore;
    }

    /** @return 是否由這次呼叫取消；已經取消時為 {@code false} */
    @Transactional
    public boolean handle(CancelLoadCommand command) {
        OutboundLoad load = loadingService.lockLoad(command.facilityId(), command.loadId());
        boolean cartonOnLoad = load.shipmentIds().stream()
                .flatMap(shipmentId -> cartonStore.findByShipmentId(shipmentId).stream())
                .anyMatch(Carton::isLoaded);
        if (cartonOnLoad && load.handedOverAt() == null) {
            throw new ApplicationConflictException(
                    LoadingErrorCode.CARTONS_ON_LOAD, "Cartons are still on the load: " + load.id());
        }
        for (UUID shipmentId : load.shipmentIds()) {
            load.removeShipment(shipmentId);
            outboundLoadRecordStore.save(
                    load.shipmentRemovedRecord(shipmentId, command.reason(), command.cancelledAt(), command.userId()));
        }
        if (!load.cancel()) {
            return false;
        }
        outboundLoadStore.save(load);
        outboundLoadRecordStore.save(load.cancelledRecord(command.reason(), command.cancelledAt(), command.userId()));
        return true;
    }
}

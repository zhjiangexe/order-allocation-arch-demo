package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadRecordStore;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadRecordType;
import com.flowzati.archone.outbound.process.application.enums.LoadingErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.HandOverLoadCommand;
import com.flowzati.archone.outbound.process.application.result.LoadDepartureResult;
import com.flowzati.archone.outbound.process.application.result.ShipmentLoadingProblems;
import com.flowzati.archone.outbound.process.application.service.LoadingService;
import com.flowzati.archone.outbound.process.application.service.LoadingService.DepartingShipment;
import com.flowzati.archone.outbound.shipment.application.invocation.HandOverShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.usecase.HandOverShipmentUsecase;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 確認交接：這班車的每張單交給物流商、司機或取貨人，之後扣庫存、訂單履約完成。
 *
 * <p>交接前再檢查一次，停止加箱之後才取消的單在這裡擋下，要先移出。整班車在同一個交易內完成，不會只交接一部分。
 */
@Service
public class HandOverLoadUsecase {

    private final LoadingService loadingService;
    private final OutboundLoadStore outboundLoadStore;
    private final OutboundLoadRecordStore outboundLoadRecordStore;
    private final HandOverShipmentUsecase handOverShipmentUsecase;

    public HandOverLoadUsecase(
            LoadingService loadingService,
            OutboundLoadStore outboundLoadStore,
            OutboundLoadRecordStore outboundLoadRecordStore,
            HandOverShipmentUsecase handOverShipmentUsecase) {
        this.loadingService = loadingService;
        this.outboundLoadStore = outboundLoadStore;
        this.outboundLoadRecordStore = outboundLoadRecordStore;
        this.handOverShipmentUsecase = handOverShipmentUsecase;
    }

    /** 已經交接的班車再送一次，結果相同，不會再扣一次庫存。 */
    @Transactional
    public LoadDepartureResult handle(HandOverLoadCommand command) {
        OutboundLoad load = loadingService.lockLoad(command.facilityId(), command.loadId());
        if (load.handedOverAt() != null) {
            return LoadDepartureResult.done();
        }
        List<DepartingShipment> shipments = loadingService.departingShipments(load, command.owners());
        if (load.loadingClosedAt() != null) {
            List<ShipmentLoadingProblems> blocked = LoadingService.blocked(shipments);
            if (!blocked.isEmpty()) {
                return LoadDepartureResult.blockedBy(blocked);
            }
            if (shipments.isEmpty()) {
                throw new ApplicationConflictException(
                        LoadingErrorCode.NOTHING_LOADED, "Nothing is on the load: " + load.id());
            }
        }
        load.handOver(command.receiverName(), command.handedOverAt());
        shipments.forEach(departing -> handOverShipmentUsecase.handle(
                new HandOverShipmentCommand(departing.shipment().id(), command.handedOverAt(), command.userId())));
        outboundLoadStore.save(load);
        outboundLoadRecordStore.save(
                load.progressRecord(OutboundLoadRecordType.HANDED_OVER, command.handedOverAt(), command.userId()));
        return LoadDepartureResult.done();
    }
}

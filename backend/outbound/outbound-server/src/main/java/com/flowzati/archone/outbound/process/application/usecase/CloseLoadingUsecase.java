package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadRecordStore;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadRecordType;
import com.flowzati.archone.outbound.process.application.enums.LoadingErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.CloseLoadingCommand;
import com.flowzati.archone.outbound.process.application.result.LoadDepartureResult;
import com.flowzati.archone.outbound.process.application.result.ShipmentLoadingProblems;
import com.flowzati.archone.outbound.process.application.service.LoadingService;
import com.flowzati.archone.outbound.process.application.service.LoadingService.DepartingShipment;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 停止加箱：之後不能再掃箱上車，可以列印交接清單。
 *
 * <p>班車上每張單都要整張在車上、沒有任何問題才能停止；有問題的單要先移出，或把箱子補上車。
 */
@Service
public class CloseLoadingUsecase {

    private final LoadingService loadingService;
    private final OutboundLoadStore outboundLoadStore;
    private final OutboundLoadRecordStore outboundLoadRecordStore;

    public CloseLoadingUsecase(
            LoadingService loadingService,
            OutboundLoadStore outboundLoadStore,
            OutboundLoadRecordStore outboundLoadRecordStore) {
        this.loadingService = loadingService;
        this.outboundLoadStore = outboundLoadStore;
        this.outboundLoadRecordStore = outboundLoadRecordStore;
    }

    /** 已經停止加箱的班車再送一次，結果相同。 */
    @Transactional
    public LoadDepartureResult handle(CloseLoadingCommand command) {
        OutboundLoad load = loadingService.lockLoad(command.facilityId(), command.loadId());
        if (load.loadingClosedAt() != null) {
            return LoadDepartureResult.done();
        }
        load.requireOpen();
        List<DepartingShipment> shipments = loadingService.departingShipments(load, command.owners());
        List<ShipmentLoadingProblems> blocked = LoadingService.blocked(shipments);
        if (!blocked.isEmpty()) {
            return LoadDepartureResult.blockedBy(blocked);
        }
        if (shipments.isEmpty()) {
            throw new ApplicationConflictException(
                    LoadingErrorCode.NOTHING_LOADED, "Nothing is on the load: " + load.id());
        }
        load.closeLoading(command.closedAt());
        outboundLoadStore.save(load);
        outboundLoadRecordStore.save(
                load.progressRecord(OutboundLoadRecordType.LOADING_CLOSED, command.closedAt(), command.userId()));
        return LoadDepartureResult.done();
    }
}

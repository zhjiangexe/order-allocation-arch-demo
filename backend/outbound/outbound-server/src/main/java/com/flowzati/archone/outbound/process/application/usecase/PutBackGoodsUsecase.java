package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationRuleViolationException;
import com.flowzati.archone.outbound.process.application.enums.PutbackProcessErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.PutBackGoodsCommand;
import com.flowzati.archone.outbound.process.application.result.PutbackWorkView;
import com.flowzati.archone.outbound.process.application.service.PutbackService;
import com.flowzati.archone.outbound.process.application.service.PutbackService.LockedPutbackWork;
import com.flowzati.archone.outbound.process.application.store.PutbackWorkViewStore;
import com.flowzati.archone.outbound.putback.application.event.PutbackConfirmed;
import com.flowzati.archone.outbound.putback.application.port.PutbackConfirmedPublisher;
import com.flowzati.archone.outbound.putback.application.store.PutbackLocationSourceStore;
import com.flowzati.archone.outbound.putback.domain.enums.PutbackRecordType;
import com.flowzati.archone.outbound.putback.domain.valueobject.PutbackRecord;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 把取消的單拿走的貨放回儲位，並通知庫存這幾件可以再答應給別的訂單。 */
@Service
public class PutBackGoodsUsecase {

    private final PutbackService putbackService;
    private final PutbackLocationSourceStore putbackLocationSourceStore;
    private final PutbackConfirmedPublisher putbackConfirmedPublisher;
    private final PutbackWorkViewStore putbackWorkViewStore;

    public PutBackGoodsUsecase(
            PutbackService putbackService,
            PutbackLocationSourceStore putbackLocationSourceStore,
            PutbackConfirmedPublisher putbackConfirmedPublisher,
            PutbackWorkViewStore putbackWorkViewStore) {
        this.putbackService = putbackService;
        this.putbackLocationSourceStore = putbackLocationSourceStore;
        this.putbackConfirmedPublisher = putbackConfirmedPublisher;
        this.putbackWorkViewStore = putbackWorkViewStore;
    }

    @Transactional
    public PutbackWorkView handle(PutBackGoodsCommand command) {
        LockedPutbackWork locked = putbackService.lock(command.putbackWorkId(), command.owners());
        PutbackRecord putback = new PutbackRecord(
                command.putbackId(),
                command.pickTaskId(),
                PutbackRecordType.PUT_BACK,
                command.quantity(),
                command.locationId(),
                null,
                command.unscannableReason(),
                command.putBackAt(),
                command.userId());
        if (!putbackService.isRecorded(putback)) {
            Shipment shipment = locked.shipment();
            if (!putbackLocationSourceStore.existsInFacility(shipment.facilityId(), command.locationId())) {
                throw new ApplicationRuleViolationException(
                        PutbackProcessErrorCode.LOCATION_NOT_IN_FACILITY,
                        "Scanned location is not a storage location of this facility: " + command.locationId());
            }
            locked.work().putBack(putback, command.scannedSkuCode());
            putbackService.save(locked.work(), putback);
            putbackConfirmedPublisher.publish(new PutbackConfirmed(
                    putback.id(),
                    shipment.id(),
                    shipment.stockOperationId(),
                    shipment.orderId(),
                    putback.pickTaskId(),
                    putback.locationId(),
                    putback.quantity(),
                    putback.recordedAt(),
                    putback.userId()));
        }
        return putbackWorkViewStore.get(command.putbackWorkId());
    }
}

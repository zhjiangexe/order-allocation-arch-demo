package com.flowzati.archone.fulfillment.application.usecase;

import com.flowzati.archone.fulfillment.application.enums.FulfillmentCancellationStatus;
import com.flowzati.archone.fulfillment.application.invocation.FulfillmentCancellationCommand;
import com.flowzati.archone.fulfillment.application.port.CancellationWorkflowPort;
import com.flowzati.archone.fulfillment.application.result.FulfillmentCancellationResult;
import com.flowzati.archone.fulfillment.application.state.CancellationRecord;
import com.flowzati.archone.fulfillment.application.store.CancellationRecordStore;

/** Submits a cancellation request to the externally managed fulfillment workflow. */
public class RequestWorkflowCancellationUsecase {

    private final CancellationWorkflowPort cancellationWorkflowPort;
    private final CancellationRecordStore recordStore;

    public RequestWorkflowCancellationUsecase(
            CancellationWorkflowPort cancellationWorkflowPort, CancellationRecordStore recordStore) {
        this.cancellationWorkflowPort = cancellationWorkflowPort;
        this.recordStore = recordStore;
    }

    /**
     * 流程回覆之後才記錄，流程沒有收到的申請不會留下紀錄。回覆後、記錄前中斷時，以同一個申請編號重送會補上；
     * 同一次申請只留一筆。
     */
    public FulfillmentCancellationResult request(FulfillmentCancellationCommand command) {
        FulfillmentCancellationResult result = cancellationWorkflowPort.request(command);
        boolean rejected = result.status() == FulfillmentCancellationStatus.REJECTED;
        boolean inEffect = result.status() != FulfillmentCancellationStatus.CONFLICT
                && command.requestId().equals(result.effectiveRequestId());
        if (rejected || inEffect) {
            recordStore.save(CancellationRecord.requested(command));
        }
        if (rejected) {
            recordStore.save(CancellationRecord.rejected(command.orderId(), command.requestId()));
        }
        return result;
    }
}

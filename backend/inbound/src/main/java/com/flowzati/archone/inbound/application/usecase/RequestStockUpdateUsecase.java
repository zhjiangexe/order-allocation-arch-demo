package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.inbound.application.invocation.RequestStockUpdateCommand;
import com.flowzati.archone.inbound.application.port.StockUpdateWorkflowPort;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.domain.enums.PutawayStatus;

/** 把還沒加進庫存的上架紀錄交給庫存更新流程。標示需要處理後才送達的也要處理，因為貨已經上架。 */
public class RequestStockUpdateUsecase {

    private final InboundOrderStore inboundOrderStore;
    private final StockUpdateWorkflowPort stockUpdateWorkflowPort;

    public RequestStockUpdateUsecase(
            InboundOrderStore inboundOrderStore, StockUpdateWorkflowPort stockUpdateWorkflowPort) {
        this.inboundOrderStore = inboundOrderStore;
        this.stockUpdateWorkflowPort = stockUpdateWorkflowPort;
    }

    public void request(RequestStockUpdateCommand command) {
        inboundOrderStore
                .findIdByPutawayId(command.putawayId())
                .flatMap(inboundOrderStore::findById)
                .ifPresent(order -> order.putaway(command.putawayId())
                        .filter(putaway -> putaway.status() != PutawayStatus.STOCKED)
                        .ifPresent(putaway -> stockUpdateWorkflowPort.request(order, putaway)));
    }
}

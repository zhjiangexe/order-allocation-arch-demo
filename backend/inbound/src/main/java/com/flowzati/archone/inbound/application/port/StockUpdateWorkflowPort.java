package com.flowzati.archone.inbound.application.port;

import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.entity.Putaway;

/** 由外部流程引擎（Temporal 模式）管理的庫存更新流程。 */
public interface StockUpdateWorkflowPort {

    /** 沒有流程時啟動，已有流程時通知它再試一次。同一次要求重送時不得重複執行，也不得失敗（訊息可能重送）。 */
    void request(InboundOrder order, Putaway putaway);
}

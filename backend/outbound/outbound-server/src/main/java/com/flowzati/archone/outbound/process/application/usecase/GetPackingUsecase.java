package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.process.application.invocation.GetPackingQuery;
import com.flowzati.archone.outbound.process.application.result.PackingView;
import com.flowzati.archone.outbound.process.application.service.PackingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 打開或重新整理包裝畫面：一張出貨單要裝什麼、裝了哪些箱子、還有什麼問題。 */
@Service
public class GetPackingUsecase {

    private final PackingService packingService;

    public GetPackingUsecase(PackingService packingService) {
        this.packingService = packingService;
    }

    @Transactional(readOnly = true)
    public PackingView get(GetPackingQuery query) {
        return packingService.view(packingService.requireShipment(query.shipmentId(), query.owners()));
    }
}

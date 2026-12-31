package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.loading.application.store.OutboundLoadStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import com.flowzati.archone.outbound.process.application.invocation.GetCartonStagingQuery;
import com.flowzati.archone.outbound.process.application.result.CartonStagingView;
import com.flowzati.archone.outbound.process.application.service.CartonStagingService;
import com.flowzati.archone.outbound.process.application.service.CartonStagingService.StageableCarton;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 掃到箱號時，告訴人員這一箱要放到哪個門口；不能集貨的箱子在這裡就說明原因。 */
@Service
public class GetCartonStagingUsecase {

    private final CartonStagingService cartonStagingService;
    private final OutboundLoadStore outboundLoadStore;

    public GetCartonStagingUsecase(CartonStagingService cartonStagingService, OutboundLoadStore outboundLoadStore) {
        this.cartonStagingService = cartonStagingService;
        this.outboundLoadStore = outboundLoadStore;
    }

    @Transactional(readOnly = true)
    public CartonStagingView get(GetCartonStagingQuery query) {
        StageableCarton stageable = cartonStagingService.requireStageable(
                cartonStagingService.requireShipmentId(query.cartonNo()),
                query.cartonNo(),
                query.facilityId(),
                query.owners());
        OutboundLoad load = outboundLoadStore
                .findByShipmentId(stageable.shipment().id())
                .orElseThrow(() -> cartonStagingService.notOnLoad(query.cartonNo()));
        return CartonStagingView.from(stageable.shipment(), load, stageable.packedCartons(), stageable.carton());
    }
}

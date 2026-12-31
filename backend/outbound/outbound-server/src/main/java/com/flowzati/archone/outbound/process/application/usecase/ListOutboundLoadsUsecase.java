package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.outbound.process.application.result.OutboundLoadView;
import com.flowzati.archone.outbound.process.application.store.OutboundLoadViewStore;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 一座倉庫的班車清單，每班車列出要載走的出貨單與集貨進度。 */
@Service
public class ListOutboundLoadsUsecase {

    /** 一次最多列出的班車數。 */
    private static final int LIMIT = 200;

    private final OutboundLoadViewStore outboundLoadViewStore;

    public ListOutboundLoadsUsecase(OutboundLoadViewStore outboundLoadViewStore) {
        this.outboundLoadViewStore = outboundLoadViewStore;
    }

    @Transactional(readOnly = true)
    public List<OutboundLoadView> list(UUID facilityId, AccessibleOwners owners) {
        return outboundLoadViewStore.findByFacility(facilityId, LIMIT).stream()
                .map(load -> load.withShipments(load.shipments().stream()
                        .filter(shipment -> owners.includes(shipment.ownerId()))
                        .filter(OutboundLoadView.LoadShipment::needsAttention)
                        .toList()))
                .toList();
    }
}

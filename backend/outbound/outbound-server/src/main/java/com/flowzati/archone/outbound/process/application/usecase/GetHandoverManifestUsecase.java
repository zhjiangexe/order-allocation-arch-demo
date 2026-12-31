package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadErrorCode;
import com.flowzati.archone.outbound.process.application.enums.LoadingErrorCode;
import com.flowzati.archone.outbound.process.application.result.HandoverManifestView;
import com.flowzati.archone.outbound.process.application.store.OutboundLoadViewStore;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 列印交接清單要的內容；停止加箱之後才有，交接後可以再印。 */
@Service
public class GetHandoverManifestUsecase {

    private final OutboundLoadViewStore outboundLoadViewStore;

    public GetHandoverManifestUsecase(OutboundLoadViewStore outboundLoadViewStore) {
        this.outboundLoadViewStore = outboundLoadViewStore;
    }

    @Transactional(readOnly = true)
    public HandoverManifestView get(UUID facilityId, UUID loadId, AccessibleOwners owners) {
        HandoverManifestView manifest = outboundLoadViewStore
                .findManifest(facilityId, loadId)
                .orElseThrow(() ->
                        new NotFoundException(OutboundLoadErrorCode.NOT_FOUND, "Outbound load not found: " + loadId));
        if (manifest.loadingClosedAt() == null) {
            throw new ApplicationConflictException(
                    LoadingErrorCode.MANIFEST_NOT_READY, "Loading is not closed yet: " + loadId);
        }
        // 少列一張單的清單會讓司機簽錯內容，所以看不到其中任何一個貨主就整份拒絕。
        manifest.shipments().forEach(shipment -> owners.requireAccess(shipment.ownerId()));
        return manifest;
    }
}

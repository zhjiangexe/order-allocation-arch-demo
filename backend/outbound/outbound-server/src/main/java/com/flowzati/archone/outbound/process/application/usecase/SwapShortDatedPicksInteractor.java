package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.process.application.invocation.UnreleaseShipmentCommand;
import com.flowzati.archone.outbound.process.application.store.ShortDatedGoodsStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.wave.application.invocation.ReleaseWaveCommand;
import com.flowzati.archone.outbound.wave.application.usecase.ReleaseWaveUsecase;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 已放行、還沒開始揀的單，指定的那一批過期或變得不夠新鮮時換一批：收回後馬上重新放行，庫存會重新選批。沒有別批可拿時，
 * 這張單照缺貨的規則停下來等貨。
 *
 * <p>收回與放行是兩個交易。中間中斷時，這張單留在待放行，由人員照常放行。
 */
@Service
public class SwapShortDatedPicksInteractor {

    private static final Logger log = LoggerFactory.getLogger(SwapShortDatedPicksInteractor.class);
    private static final int BATCH_LIMIT = 200;
    private static final String REASON = "指定的貨不夠新鮮，系統換一批";

    private final ShortDatedGoodsStore shortDatedGoodsStore;
    private final ShipmentStore shipmentStore;
    private final UnreleaseShipmentUsecase unreleaseShipmentUsecase;
    private final ReleaseWaveUsecase releaseWaveUsecase;
    private final BusinessClock clock;

    public SwapShortDatedPicksInteractor(
            ShortDatedGoodsStore shortDatedGoodsStore,
            ShipmentStore shipmentStore,
            UnreleaseShipmentUsecase unreleaseShipmentUsecase,
            ReleaseWaveUsecase releaseWaveUsecase,
            BusinessClock clock) {
        this.shortDatedGoodsStore = shortDatedGoodsStore;
        this.shipmentStore = shipmentStore;
        this.unreleaseShipmentUsecase = unreleaseShipmentUsecase;
        this.releaseWaveUsecase = releaseWaveUsecase;
        this.clock = clock;
    }

    public void execute() {
        shortDatedGoodsStore.findUnstartedShipments(clock.today(), BATCH_LIMIT).forEach(this::swap);
    }

    private void swap(UUID shipmentId) {
        try {
            boolean unreleased = unreleaseShipmentUsecase.execute(
                    new UnreleaseShipmentCommand(shipmentId, AccessibleOwners.all(), null, REASON, clock.instant()));
            if (!unreleased) {
                return;
            }
            Shipment shipment = shipmentStore
                    .findById(shipmentId)
                    .orElseThrow(() -> new IllegalStateException("Shipment not found: " + shipmentId));
            releaseWaveUsecase.handle(new ReleaseWaveCommand(
                    IdGenerator.nextId(),
                    shipment.facilityId(),
                    null,
                    null,
                    List.of(shipmentId),
                    clock.instant(),
                    null));
        } catch (RuntimeException exception) {
            // 多半是剛好有人開始揀：改由上車前的檢查攔下。其他單照常處理。
            log.atWarn()
                    .addKeyValue("shipmentId", shipmentId)
                    .setCause(exception)
                    .log("Short-dated pick was not swapped; deferred until the next run");
        }
    }
}

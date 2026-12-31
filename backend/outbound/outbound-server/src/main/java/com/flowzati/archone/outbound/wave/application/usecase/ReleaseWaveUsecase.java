package com.flowzati.archone.outbound.wave.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.wave.application.enums.WaveApplicationErrorCode;
import com.flowzati.archone.outbound.wave.application.event.WaveReleased;
import com.flowzati.archone.outbound.wave.application.invocation.ReleaseWaveCommand;
import com.flowzati.archone.outbound.wave.application.port.WaveReleasedPublisher;
import com.flowzati.archone.outbound.wave.application.result.ReleaseWaveResult;
import com.flowzati.archone.outbound.wave.application.store.WaveStore;
import com.flowzati.archone.outbound.wave.domain.aggregate.Wave;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 放行一批出貨單並記下這一次放行。
 *
 * <p>出貨單的狀態由同步事件在同一個交易內更新。選到的單在送出前已被別人放行或取消時略過，其餘照常放行。
 */
@Service
public class ReleaseWaveUsecase {

    private static final Logger log = LoggerFactory.getLogger(ReleaseWaveUsecase.class);

    private final WaveStore waveStore;
    private final ShipmentStore shipmentStore;
    private final WaveReleasedPublisher waveReleasedPublisher;

    public ReleaseWaveUsecase(
            WaveStore waveStore, ShipmentStore shipmentStore, WaveReleasedPublisher waveReleasedPublisher) {
        this.waveStore = waveStore;
        this.shipmentStore = shipmentStore;
        this.waveReleasedPublisher = waveReleasedPublisher;
    }

    /** 同一個波次 ID 重送時回傳第一次的結果，不會再放行一次。 */
    @Transactional
    public ReleaseWaveResult handle(ReleaseWaveCommand command) {
        return waveStore
                .findById(command.waveId())
                .map(wave -> result(wave, command))
                .orElseGet(() -> release(command));
    }

    private ReleaseWaveResult release(ReleaseWaveCommand command) {
        List<UUID> releasable = new ArrayList<>();
        for (UUID shipmentId : command.shipmentIds()) {
            Shipment shipment = shipmentStore
                    .findById(shipmentId)
                    .orElseThrow(() -> new IllegalArgumentException("Shipment not found: " + shipmentId));
            requireMatchesSelection(shipment, command);
            if (shipment.isReleasable()) {
                releasable.add(shipmentId);
            }
        }
        if (releasable.isEmpty()) {
            throw new ApplicationConflictException(
                    WaveApplicationErrorCode.NO_RELEASABLE_SHIPMENT,
                    "None of the selected shipments is waiting for release any more");
        }
        Wave wave = new Wave(
                command.waveId(),
                command.facilityId(),
                command.ownerId(),
                command.dispatchByCutoff(),
                releasable,
                command.releasedAt(),
                command.releasedBy());
        waveStore.save(wave);
        waveReleasedPublisher.publish(
                new WaveReleased(wave.id(), wave.shipmentIds(), wave.releasedAt(), wave.releasedBy()));
        log.info(
                "Outbound wave released: waveId={}, facilityId={}, shipmentCount={}",
                wave.id(),
                wave.facilityId(),
                releasable.size());
        return result(wave, command);
    }

    /** 波次記下的條件必須是真的：不符合條件的單不能混進這一次放行。 */
    private static void requireMatchesSelection(Shipment shipment, ReleaseWaveCommand command) {
        if (!shipment.facilityId().equals(command.facilityId())
                || (command.ownerId() != null && !command.ownerId().equals(shipment.ownerId()))
                || (command.dispatchByCutoff() != null && shipment.dispatchBy().isAfter(command.dispatchByCutoff()))) {
            throw new IllegalArgumentException("Shipment does not match the release selection: " + shipment.id());
        }
    }

    private static ReleaseWaveResult result(Wave wave, ReleaseWaveCommand command) {
        return new ReleaseWaveResult(
                wave.id(),
                wave.shipmentIds(),
                command.shipmentIds().stream()
                        .filter(shipmentId -> !wave.shipmentIds().contains(shipmentId))
                        .toList());
    }
}

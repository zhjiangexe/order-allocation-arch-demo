package com.flowzati.archone.outbound.wave.application.usecase;

import com.flowzati.archone.outbound.wave.application.event.WaveReleased;
import com.flowzati.archone.outbound.wave.application.invocation.ReleaseWaveCommand;
import com.flowzati.archone.outbound.wave.application.port.WaveReleasedPublisher;
import com.flowzati.archone.outbound.wave.application.store.WaveStore;
import com.flowzati.archone.outbound.wave.domain.aggregate.Wave;
import com.flowzati.archone.outbound.wave.domain.enums.WaveStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 凍結已規劃的 Wave 並放行其中的出貨單。
 *
 * <p>出貨單的狀態由同步事件在同一個交易內更新。規劃後、放行前取消的出貨單仍留在分配紀錄裡，但不會放行。
 */
@Service
public class ReleaseWaveUsecase {

    private static final Logger log = LoggerFactory.getLogger(ReleaseWaveUsecase.class);

    private final WaveStore waveStore;
    private final WaveReleasedPublisher waveReleasedPublisher;

    public ReleaseWaveUsecase(WaveStore waveStore, WaveReleasedPublisher waveReleasedPublisher) {
        this.waveStore = waveStore;
        this.waveReleasedPublisher = waveReleasedPublisher;
    }

    @Transactional
    public Wave handle(ReleaseWaveCommand command) {
        Wave wave = requiredWave(command);
        if (wave.status() != WaveStatus.PLANNED) {
            return wave;
        }

        wave.release(command.releasedAt());
        waveStore.save(wave);
        waveReleasedPublisher.publish(new WaveReleased(
                wave.id(),
                wave.assignments().stream()
                        .map(assignment -> assignment.shipmentId())
                        .toList(),
                command.releasedAt()));
        log.info(
                "Outbound wave released: waveId={}, shipmentCount={}",
                wave.id(),
                wave.assignments().size());
        return wave;
    }

    private Wave requiredWave(ReleaseWaveCommand command) {
        return waveStore
                .findById(command.waveId())
                .orElseThrow(() -> new IllegalStateException("Wave not found: " + command.waveId()));
    }
}

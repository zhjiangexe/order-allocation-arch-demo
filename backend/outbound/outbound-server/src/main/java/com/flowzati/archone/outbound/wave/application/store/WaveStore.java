package com.flowzati.archone.outbound.wave.application.store;

import com.flowzati.archone.outbound.wave.domain.aggregate.Wave;
import java.util.Optional;
import java.util.UUID;

/** Wave persistence port；infrastructure implementation 不放在 outbound core。 */
public interface WaveStore {

    Optional<Wave> findById(UUID waveId);

    void save(Wave wave);
}

package com.flowzati.archone.outbound.wave.application.store;

import com.flowzati.archone.outbound.wave.domain.aggregate.Wave;
import java.util.Optional;
import java.util.UUID;

/** 波次的保存；只能新增。 */
public interface WaveStore {

    Optional<Wave> findById(UUID waveId);

    /** 必須與出貨單狀態的改變在同一個交易內。 */
    void save(Wave wave);
}

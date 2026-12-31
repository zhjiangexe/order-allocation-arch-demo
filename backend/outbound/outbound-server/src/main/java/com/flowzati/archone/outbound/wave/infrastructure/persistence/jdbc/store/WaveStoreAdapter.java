package com.flowzati.archone.outbound.wave.infrastructure.persistence.jdbc.store;

import com.flowzati.archone.outbound.wave.application.store.WaveStore;
import com.flowzati.archone.outbound.wave.domain.aggregate.Wave;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 波次只新增、不修改，因此不需要 JPA 的變更追蹤。 */
@Repository
public class WaveStoreAdapter implements WaveStore {

    private static final String INSERT_WAVE = """
      INSERT INTO outbound_waves (id, facility_id, owner_id, dispatch_by_cutoff, released_at, released_by)
      VALUES (:id, :facilityId, CAST(:ownerId AS UUID), CAST(:dispatchByCutoff AS TIMESTAMPTZ), :releasedAt,
              CAST(:releasedBy AS UUID))
      """;

    private static final String INSERT_SHIPMENT = """
      INSERT INTO outbound_wave_shipments (wave_id, shipment_id) VALUES (:waveId, :shipmentId)
      """;

    private static final String BY_ID = """
      SELECT facility_id, owner_id, dispatch_by_cutoff, released_at, released_by
        FROM outbound_waves
       WHERE id = ?
      """;

    private static final String SHIPMENTS = """
      SELECT shipment_id FROM outbound_wave_shipments WHERE wave_id = ? ORDER BY shipment_id
      """;

    private final JdbcClient jdbcClient;

    public WaveStoreAdapter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<Wave> findById(UUID waveId) {
        List<UUID> shipmentIds =
                jdbcClient.sql(SHIPMENTS).param(waveId).query(UUID.class).list();
        return jdbcClient
                .sql(BY_ID)
                .param(waveId)
                .query((row, ignored) -> {
                    Timestamp cutoff = row.getTimestamp("dispatch_by_cutoff");
                    return new Wave(
                            waveId,
                            row.getObject("facility_id", UUID.class),
                            row.getObject("owner_id", UUID.class),
                            cutoff == null ? null : cutoff.toInstant(),
                            shipmentIds,
                            row.getTimestamp("released_at").toInstant(),
                            row.getObject("released_by", UUID.class));
                })
                .optional();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(Wave wave) {
        jdbcClient
                .sql(INSERT_WAVE)
                .param("id", wave.id())
                .param("facilityId", wave.facilityId())
                .param("ownerId", wave.ownerId())
                .param(
                        "dispatchByCutoff",
                        wave.dispatchByCutoff() == null ? null : Timestamp.from(wave.dispatchByCutoff()))
                .param("releasedAt", Timestamp.from(wave.releasedAt()))
                .param("releasedBy", wave.releasedBy())
                .update();
        for (UUID shipmentId : wave.shipmentIds()) {
            jdbcClient
                    .sql(INSERT_SHIPMENT)
                    .param("waveId", wave.id())
                    .param("shipmentId", shipmentId)
                    .update();
        }
    }
}

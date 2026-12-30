package com.flowzati.archone.outbound.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.contracts.outbound.v1.ShipmentReleasedIntegrationEvent;
import com.flowzati.archone.outbound.process.application.invocation.ReleaseShipmentsCommand;
import com.flowzati.archone.outbound.process.application.usecase.ReleaseShipmentsUsecase;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.MovementLine;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentReleasedPublisher;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.outbound.wave.application.invocation.PlanWaveCommand;
import com.flowzati.archone.outbound.wave.application.invocation.ReleaseWaveCommand;
import com.flowzati.archone.outbound.wave.application.usecase.PlanWaveUsecase;
import com.flowzati.archone.outbound.wave.application.usecase.ReleaseWaveUsecase;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.IllegalTransactionStateException;

/**
 * Outbound 內部事件的 Listener 與 Usecase 必須在發布事件的那個交易內執行：任何一方失敗，兩邊一起 rollback，
 * 不會留下「波次已放行、庫存卻沒收到通知」的半套狀態。
 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
class WarehouseProcessEventTransactionIntegrationTest {

    private static final Instant NOW = PostgreSQLTestConfiguration.NOW;

    @Autowired
    private CreateShipmentUsecase createShipmentUsecase;

    @Autowired
    private PlanWaveUsecase planWaveUsecase;

    @Autowired
    private ReleaseWaveUsecase releaseWaveUsecase;

    @Autowired
    private ReleaseShipmentsUsecase releaseShipmentsUsecase;

    @Autowired
    private ShipmentStore shipmentStore;

    @MockitoSpyBean
    private ShipmentReleasedPublisher shipmentReleasedPublisher;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void clearDatabase() {
        jdbcTemplate.update("DELETE FROM event_outbox");
        jdbcTemplate.update("DELETE FROM outbound_dispatches");
        jdbcTemplate.update("DELETE FROM outbound_pick_tasks");
        jdbcTemplate.update("DELETE FROM outbound_picking_works");
        jdbcTemplate.update("DELETE FROM outbound_shipment_lines");
        jdbcTemplate.update("DELETE FROM outbound_wave_assignments");
        jdbcTemplate.update("DELETE FROM outbound_waves");
        // 操作紀錄不准刪除，只能整張清空。
        jdbcTemplate.execute("TRUNCATE outbound_shipment_records");
        jdbcTemplate.update("DELETE FROM outbound_shipments");
    }

    @Test
    @DisplayName("波次放行後，同一交易內更新出貨單並通知庫存指定儲位")
    void releasingAWavePublishesTheReleasedShipmentInTheSameTransaction() {
        UUID shipmentId = createShipment();
        UUID waveId = planWave(shipmentId);

        releaseWaveUsecase.handle(new ReleaseWaveCommand(waveId, NOW));

        assertThat(waveStatus(waveId)).isEqualTo("RELEASED");
        assertThat(releasedEventCount(shipmentId)).isOne();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbound_picking_works", Integer.class))
                .isZero();
        assertThat(shipmentStore.findById(shipmentId).orElseThrow().status()).isEqualTo(ShipmentStatus.RELEASED);
    }

    @Test
    @DisplayName("Listener 的 Usecase 失敗時，波次放行本身也一起 rollback")
    void listenerFailureRollsBackTheWaveRelease() {
        UUID shipmentId = createShipment();
        UUID waveId = planWave(shipmentId);
        ShipmentStatus statusBeforeRelease =
                shipmentStore.findById(shipmentId).orElseThrow().status();
        doThrow(new IllegalStateException("event write failed"))
                .when(shipmentReleasedPublisher)
                .publish(any());

        assertThatThrownBy(() -> releaseWaveUsecase.handle(new ReleaseWaveCommand(waveId, NOW)))
                .hasMessage("event write failed");

        assertThat(waveStatus(waveId)).isEqualTo("PLANNED");
        assertThat(shipmentStore.findById(shipmentId).orElseThrow().status()).isEqualTo(statusBeforeRelease);
        assertThat(releasedEventCount(shipmentId)).isZero();
    }

    @Test
    @DisplayName("Listener 的 Usecase 不能脫離發布者的交易單獨執行")
    void processUsecasesRefuseToRunOutsideThePublishersTransaction() {
        UUID shipmentId = createShipment();

        assertThatThrownBy(() -> releaseShipmentsUsecase.execute(
                        new ReleaseShipmentsCommand(UUID.randomUUID(), List.of(shipmentId), NOW)))
                .isInstanceOf(IllegalTransactionStateException.class);

        assertThat(releasedEventCount(shipmentId)).isZero();
    }

    private UUID createShipment() {
        UUID shipmentId = UUID.randomUUID();
        createShipmentUsecase.handle(new CreateShipmentCommand(
                shipmentId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                List.of(new MovementLine(UUID.randomUUID(), UUID.randomUUID(), "SKU-1", 3)),
                NOW.plusSeconds(3600),
                50,
                NOW));
        return shipmentId;
    }

    private UUID planWave(UUID shipmentId) {
        UUID waveId = UUID.randomUUID();
        var shipment = shipmentStore.findById(shipmentId).orElseThrow();
        planWaveUsecase.handle(new PlanWaveCommand(
                waveId, shipment.facilityId(), "SIT", shipment.dispatchBy(), 1, 1, 1, 3, NOW, List.of(shipmentId)));
        return waveId;
    }

    private int releasedEventCount(UUID shipmentId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM event_outbox WHERE aggregateid = ? AND type = ?",
                Integer.class,
                shipmentId.toString(),
                ShipmentReleasedIntegrationEvent.EVENT_TYPE);
    }

    private String waveStatus(UUID waveId) {
        return jdbcTemplate.queryForObject("SELECT status FROM outbound_waves WHERE id = ?", String.class, waveId);
    }
}

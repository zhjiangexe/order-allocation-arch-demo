package com.flowzati.archone.outbound.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.contracts.outbound.v1.ShipmentReleasedIntegrationEvent;
import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.process.application.invocation.ReleaseShipmentsCommand;
import com.flowzati.archone.outbound.process.application.invocation.UnreleaseShipmentCommand;
import com.flowzati.archone.outbound.process.application.usecase.ReleaseShipmentsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.UnreleaseShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.ExpediteShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.ListReleaseQueueQuery;
import com.flowzati.archone.outbound.shipment.application.invocation.MovementLine;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentReleasedPublisher;
import com.flowzati.archone.outbound.shipment.application.result.ReleaseQueueEntry;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentOrderSource;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentOrderSourceStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.ExpediteShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.ListReleaseQueueUsecase;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.outbound.wave.application.invocation.ReleaseWaveCommand;
import com.flowzati.archone.outbound.wave.application.usecase.ReleaseWaveUsecase;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.IllegalTransactionStateException;

/**
 * Outbound 內部事件的 Listener 與 Usecase 必須在發布事件的那個交易內執行：任何一方失敗，兩邊一起 rollback，
 * 不會留下「波次已放行、庫存卻沒收到通知」的半套狀態。也涵蓋波次只新增不修改，以及出貨清單的排序。
 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
class WarehouseProcessEventTransactionIntegrationTest {

    private static final Instant NOW = PostgreSQLTestConfiguration.NOW;
    private static final UUID FACILITY_ID = IdGenerator.nextId();
    private static final UUID OWNER_ID = IdGenerator.nextId();
    private static final UUID OTHER_OWNER_ID = IdGenerator.nextId();
    private static final UUID STAFF_ID = IdGenerator.nextId();

    @Autowired
    private CreateShipmentUsecase createShipmentUsecase;

    @Autowired
    private ReleaseWaveUsecase releaseWaveUsecase;

    @Autowired
    private ReleaseShipmentsUsecase releaseShipmentsUsecase;

    @Autowired
    private UnreleaseShipmentUsecase unreleaseShipmentUsecase;

    @Autowired
    private ExpediteShipmentUsecase expediteShipmentUsecase;

    @Autowired
    private ListReleaseQueueUsecase listReleaseQueueUsecase;

    @Autowired
    private ShipmentStore shipmentStore;

    @MockitoSpyBean
    private ShipmentReleasedPublisher shipmentReleasedPublisher;

    /** 這裡的出貨單沒有對應的訂單；讀取訂單的部分由收單到出貨的整合測試驗證。 */
    @MockitoBean
    private ShipmentOrderSourceStore shipmentOrderSourceStore;

    @BeforeEach
    void provideOrderNumbers() {
        when(shipmentOrderSourceStore.findByOrderId(any()))
                .thenAnswer(call -> Optional.of(new ShipmentOrderSource(
                        "SO-" + call.getArgument(0), DeliveryMethod.OWN_FLEET, null, "100", "台北市測試路 1 號", Map.of())));
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void clearDatabase() {
        jdbcTemplate.update("DELETE FROM event_outbox");
        jdbcTemplate.execute("TRUNCATE outbound_carton_records");
        jdbcTemplate.update("DELETE FROM outbound_cartons");
        jdbcTemplate.update("DELETE FROM outbound_packing_works");
        jdbcTemplate.execute("TRUNCATE outbound_putback_records");
        jdbcTemplate.update("DELETE FROM outbound_putback_lines");
        jdbcTemplate.update("DELETE FROM outbound_putback_works");
        jdbcTemplate.update("DELETE FROM outbound_pick_tasks");
        jdbcTemplate.update("DELETE FROM outbound_picking_works");
        jdbcTemplate.update("DELETE FROM outbound_shipment_lines");
        // 波次與操作紀錄不准刪除，只能整張清空。
        jdbcTemplate.execute("TRUNCATE outbound_wave_shipments, outbound_waves");
        jdbcTemplate.execute("TRUNCATE outbound_shipment_records");
        jdbcTemplate.update("DELETE FROM outbound_shipments");
    }

    @Test
    @DisplayName("放行後，同一交易內記下波次、更新出貨單並通知庫存指定儲位")
    void releasingAWavePublishesTheReleasedShipmentInTheSameTransaction() {
        UUID shipmentId = createShipment(FACILITY_ID, OWNER_ID, 50);
        UUID waveId = IdGenerator.nextId();

        var result = releaseWaveUsecase.handle(releaseCommand(waveId, shipmentId));
        var replayed = releaseWaveUsecase.handle(releaseCommand(waveId, shipmentId));

        assertThat(replayed).as("同一個波次 ID 重送，回傳第一次的結果").isEqualTo(result);
        assertThat(result.releasedShipmentIds()).containsExactly(shipmentId);
        assertThat(jdbcTemplate.queryForMap(
                        "SELECT facility_id, owner_id, dispatch_by_cutoff, released_at, released_by"
                                + " FROM outbound_waves WHERE id = ?",
                        waveId))
                .containsEntry("facility_id", FACILITY_ID)
                .containsEntry("owner_id", null)
                .containsEntry("dispatch_by_cutoff", null)
                .containsEntry("released_by", STAFF_ID);
        assertThat(jdbcTemplate.queryForList(
                        "SELECT shipment_id FROM outbound_wave_shipments WHERE wave_id = ?", UUID.class, waveId))
                .containsExactly(shipmentId);
        assertThat(releasedEventCount(shipmentId)).isOne();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbound_picking_works", Integer.class))
                .isZero();
        assertThat(shipmentStore.findById(shipmentId)).hasValueSatisfying(shipment -> {
            assertThat(shipment.status()).isEqualTo(ShipmentStatus.RELEASED);
            assertThat(shipment.waveId()).isEqualTo(waveId);
        });
        assertThat(jdbcTemplate.queryForList(
                        "SELECT recorded_by FROM outbound_shipment_records WHERE shipment_id = ? AND type = 'RELEASED'",
                        UUID.class,
                        shipmentId))
                .as("放行的人記在出貨單紀錄上，重送不會多一筆")
                .containsExactly(STAFF_ID);
    }

    @Test
    @DisplayName("Listener 的 Usecase 失敗時，波次放行本身也一起 rollback")
    void listenerFailureRollsBackTheWaveRelease() {
        UUID shipmentId = createShipment(FACILITY_ID, OWNER_ID, 50);
        UUID waveId = IdGenerator.nextId();
        doThrow(new IllegalStateException("event write failed"))
                .when(shipmentReleasedPublisher)
                .publish(any());

        assertThatThrownBy(() -> releaseWaveUsecase.handle(releaseCommand(waveId, shipmentId)))
                .hasMessage("event write failed");

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbound_waves", Integer.class))
                .isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbound_wave_shipments", Integer.class))
                .isZero();
        assertThat(shipmentStore.findById(shipmentId).orElseThrow().status()).isEqualTo(ShipmentStatus.CREATED);
        assertThat(releasedEventCount(shipmentId)).isZero();
    }

    @Test
    @DisplayName("Listener 的 Usecase 不能脫離發布者的交易單獨執行")
    void processUsecasesRefuseToRunOutsideThePublishersTransaction() {
        UUID shipmentId = createShipment(FACILITY_ID, OWNER_ID, 50);

        assertThatThrownBy(() -> releaseShipmentsUsecase.execute(
                        new ReleaseShipmentsCommand(IdGenerator.nextId(), List.of(shipmentId), NOW, STAFF_ID)))
                .isInstanceOf(IllegalTransactionStateException.class);

        assertThat(releasedEventCount(shipmentId)).isZero();
    }

    @Test
    @DisplayName("波次是放行當時的紀錄：寫入後不能修改或刪除，出貨單收回後仍查得到它曾屬於哪一波")
    void wavesAreKeptAsWritten() {
        UUID shipmentId = createShipment(FACILITY_ID, OWNER_ID, 50);
        UUID waveId = IdGenerator.nextId();
        releaseWaveUsecase.handle(releaseCommand(waveId, shipmentId));

        assertThatThrownBy(
                        () -> jdbcTemplate.update("UPDATE outbound_waves SET released_by = NULL WHERE id = ?", waveId))
                .hasMessageContaining("only accepts new rows");
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM outbound_wave_shipments WHERE wave_id = ?", waveId))
                .hasMessageContaining("only accepts new rows");

        assertThat(unreleaseShipmentUsecase.execute(
                        new UnreleaseShipmentCommand(shipmentId, AccessibleOwners.all(), STAFF_ID, "客戶要改地址", NOW)))
                .isTrue();

        assertThat(shipmentStore.findById(shipmentId)).hasValueSatisfying(shipment -> {
            assertThat(shipment.status()).isEqualTo(ShipmentStatus.CREATED);
            assertThat(shipment.waveId()).isNull();
        });
        assertThat(jdbcTemplate.queryForList(
                        "SELECT shipment_id FROM outbound_wave_shipments WHERE wave_id = ?", UUID.class, waveId))
                .containsExactly(shipmentId);
    }

    @Test
    @DisplayName("同一張出貨單可以放行、收回不只一次，每一次各留一筆紀錄")
    void aShipmentCanBeReleasedAndUnreleasedMoreThanOnce() {
        UUID shipmentId = createShipment(FACILITY_ID, OWNER_ID, 50);

        for (String reason : List.of("客戶要改地址", "客戶又改了一次")) {
            releaseWaveUsecase.handle(releaseCommand(IdGenerator.nextId(), shipmentId));
            assertThat(unreleaseShipmentUsecase.execute(
                            new UnreleaseShipmentCommand(shipmentId, AccessibleOwners.all(), STAFF_ID, reason, NOW)))
                    .isTrue();
        }

        assertThat(jdbcTemplate.queryForList(
                        "SELECT type || ':' || coalesce(reason, '') FROM outbound_shipment_records"
                                + " WHERE shipment_id = ? AND type IN ('RELEASED', 'UNRELEASED') ORDER BY id",
                        String.class,
                        shipmentId))
                .containsExactly("RELEASED:", "UNRELEASED:客戶要改地址", "RELEASED:", "UNRELEASED:客戶又改了一次");
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM outbound_wave_shipments WHERE shipment_id = ?",
                        Integer.class,
                        shipmentId))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("出貨清單：調到最前面的排第一，其餘依優先級與出貨期限")
    void listsTheReleaseQueueInWorkingOrder() {
        UUID low = createShipment(FACILITY_ID, OWNER_ID, 10);
        UUID high = createShipment(FACILITY_ID, OWNER_ID, 90);
        UUID urgent = createShipment(FACILITY_ID, OTHER_OWNER_ID, 10);
        UUID released = createShipment(FACILITY_ID, OWNER_ID, 50);
        createShipment(IdGenerator.nextId(), OWNER_ID, 99);
        releaseWaveUsecase.handle(releaseCommand(IdGenerator.nextId(), released));
        assertThat(expediteShipmentUsecase.execute(
                        new ExpediteShipmentCommand(urgent, AccessibleOwners.all(), STAFF_ID, "客戶加價急件", NOW)))
                .isTrue();

        var queue = listReleaseQueueUsecase.list(new ListReleaseQueueQuery(FACILITY_ID, AccessibleOwners.all()));

        assertThat(queue).extracting(ReleaseQueueEntry::shipmentId).containsExactly(urgent, high, released, low);
        assertThat(queue.getFirst()).satisfies(entry -> {
            assertThat(entry.expeditedAt()).isEqualTo(NOW);
            assertThat(entry.status()).isEqualTo(ShipmentStatus.CREATED);
            assertThat(entry.lineCount()).isEqualTo(1);
            assertThat(entry.unitCount()).isEqualTo(3);
            assertThat(entry.pickingWorkReady()).isFalse();
        });
        assertThat(queue.get(2).waveId()).isNotNull();
        assertThat(jdbcTemplate.queryForMap(
                        "SELECT recorded_by, reason FROM outbound_shipment_records"
                                + " WHERE shipment_id = ? AND type = 'EXPEDITED'",
                        urgent))
                .containsEntry("recorded_by", STAFF_ID)
                .containsEntry("reason", "客戶加價急件");

        assertThat(listReleaseQueueUsecase.list(
                        new ListReleaseQueueQuery(FACILITY_ID, AccessibleOwners.only(Set.of(OTHER_OWNER_ID)))))
                .as("貨主人員只看得到自己貨主的單")
                .extracting(ReleaseQueueEntry::shipmentId)
                .containsExactly(urgent);
        assertThat(listReleaseQueueUsecase.list(
                        new ListReleaseQueueQuery(FACILITY_ID, AccessibleOwners.only(Set.of()))))
                .isEmpty();
    }

    private ReleaseWaveCommand releaseCommand(UUID waveId, UUID... shipmentIds) {
        return new ReleaseWaveCommand(waveId, FACILITY_ID, null, null, List.of(shipmentIds), NOW, STAFF_ID);
    }

    private UUID createShipment(UUID facilityId, UUID ownerId, int releasePriority) {
        UUID shipmentId = IdGenerator.nextId();
        createShipmentUsecase.handle(new CreateShipmentCommand(
                shipmentId,
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                ownerId,
                facilityId,
                List.of(new MovementLine(IdGenerator.nextId(), IdGenerator.nextId(), "SKU-1", 3)),
                NOW.plusSeconds(3600),
                releasePriority,
                NOW));
        return shipmentId;
    }

    private int releasedEventCount(UUID shipmentId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM event_outbox WHERE aggregateid = ? AND type = ?",
                Integer.class,
                shipmentId.toString(),
                ShipmentReleasedIntegrationEvent.EVENT_TYPE);
    }
}

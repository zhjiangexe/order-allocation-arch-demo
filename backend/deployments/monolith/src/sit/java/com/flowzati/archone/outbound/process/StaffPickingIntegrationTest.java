package com.flowzati.archone.outbound.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.BusinessException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.picking.application.invocation.MarkPickShortageWaitingCommand;
import com.flowzati.archone.outbound.picking.application.invocation.ReassignPickShortageCommand;
import com.flowzati.archone.outbound.picking.application.result.PickTaskView;
import com.flowzati.archone.outbound.picking.application.usecase.MarkPickShortageWaitingUsecase;
import com.flowzati.archone.outbound.picking.application.usecase.ReassignPickShortageUsecase;
import com.flowzati.archone.outbound.picking.domain.enums.PickShortageReason;
import com.flowzati.archone.outbound.picking.domain.enums.PickingErrorCode;
import com.flowzati.archone.outbound.process.application.enums.PickingProcessErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.ConfirmGoodsFoundCommand;
import com.flowzati.archone.outbound.process.application.invocation.ConfirmScannedPickCommand;
import com.flowzati.archone.outbound.process.application.invocation.CreatePickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.GetCurrentPickingWorkQuery;
import com.flowzati.archone.outbound.process.application.invocation.ListPutbackWorksQuery;
import com.flowzati.archone.outbound.process.application.invocation.PausePickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.PutBackGoodsCommand;
import com.flowzati.archone.outbound.process.application.invocation.ReportUnreturnedGoodsCommand;
import com.flowzati.archone.outbound.process.application.invocation.StartNextPickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.TakeOverPickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.UnreleaseShipmentCommand;
import com.flowzati.archone.outbound.process.application.result.PickingWorkView;
import com.flowzati.archone.outbound.process.application.result.PutbackWorkView;
import com.flowzati.archone.outbound.process.application.usecase.ConfirmGoodsFoundUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ConfirmScannedPickUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CreatePickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.GetCurrentPickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ListPutbackWorksUsecase;
import com.flowzati.archone.outbound.process.application.usecase.PausePickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.PutBackGoodsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ReportUnreturnedGoodsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.StartNextPickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.TakeOverPickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.UnreleaseShipmentUsecase;
import com.flowzati.archone.outbound.putback.domain.enums.PutbackErrorCode;
import com.flowzati.archone.outbound.putback.domain.valueobject.FoundGoods;
import com.flowzati.archone.outbound.shipment.application.invocation.CancelShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.ExpediteShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.ListReleaseQueueQuery;
import com.flowzati.archone.outbound.shipment.application.invocation.MovementLine;
import com.flowzati.archone.outbound.shipment.application.result.ReleaseQueueEntry;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentOrderSource;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentOrderSourceStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CancelShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.ExpediteShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.ListReleaseQueueUsecase;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.outbound.wave.application.invocation.ReleaseWaveCommand;
import com.flowzati.archone.outbound.wave.application.usecase.ReleaseWaveUsecase;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** 人員揀貨在真的資料庫上：領單的順序與同時領取、確認內容的保存、接手的紀錄。 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
class StaffPickingIntegrationTest {

    private static final Instant NOW = PostgreSQLTestConfiguration.NOW;
    private static final UUID FACILITY_ID = IdGenerator.nextId();
    private static final UUID OWNER_ID = IdGenerator.nextId();
    private static final UUID OTHER_OWNER_ID = IdGenerator.nextId();
    private static final UUID STAFF_ID = IdGenerator.nextId();
    private static final UUID LOCATION_ID = IdGenerator.nextId();
    private static final LocalDate EXPIRY = LocalDate.of(2027, 6, 30);

    @Autowired
    private CreateShipmentUsecase createShipmentUsecase;

    @Autowired
    private ReleaseWaveUsecase releaseWaveUsecase;

    @Autowired
    private CreatePickingWorkUsecase createPickingWorkUsecase;

    @Autowired
    private ExpediteShipmentUsecase expediteShipmentUsecase;

    @Autowired
    private UnreleaseShipmentUsecase unreleaseShipmentUsecase;

    @Autowired
    private ListReleaseQueueUsecase listReleaseQueueUsecase;

    @Autowired
    private StartNextPickingWorkUsecase startNextPickingWorkUsecase;

    @Autowired
    private GetCurrentPickingWorkUsecase getCurrentPickingWorkUsecase;

    @Autowired
    private ConfirmScannedPickUsecase confirmScannedPickUsecase;

    @Autowired
    private TakeOverPickingWorkUsecase takeOverPickingWorkUsecase;

    @Autowired
    private PausePickingWorkUsecase pausePickingWorkUsecase;

    @Autowired
    private ReassignPickShortageUsecase reassignPickShortageUsecase;

    @Autowired
    private MarkPickShortageWaitingUsecase markPickShortageWaitingUsecase;

    @Autowired
    private ListPutbackWorksUsecase listPutbackWorksUsecase;

    @Autowired
    private ConfirmGoodsFoundUsecase confirmGoodsFoundUsecase;

    @Autowired
    private PutBackGoodsUsecase putBackGoodsUsecase;

    @Autowired
    private ReportUnreturnedGoodsUsecase reportUnreturnedGoodsUsecase;

    @Autowired
    private CancelShipmentUsecase cancelShipmentUsecase;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** 這裡的出貨單沒有對應的訂單；讀取訂單的部分由收單到出貨的整合測試驗證。 */
    @MockitoBean
    private ShipmentOrderSourceStore shipmentOrderSourceStore;

    @BeforeEach
    void provideOrderNumbers() {
        when(shipmentOrderSourceStore.findByOrderId(any()))
                .thenAnswer(call -> Optional.of(new ShipmentOrderSource(
                        "SO-" + call.getArgument(0), DeliveryMethod.OWN_FLEET, null, "100", "台北市測試路 1 號", Map.of())));
    }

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
    @DisplayName("好幾個人同時按開始，每個人拿到不同的單；重複多輪結果都一樣")
    void pickersStartingTogetherEachGetADifferentShipment() throws Exception {
        int pickers = 6;
        ExecutorService executor = Executors.newFixedThreadPool(pickers);
        try {
            for (int round = 0; round < 8; round++) {
                List<UUID> shipments = new ArrayList<>();
                for (int index = 0; index < pickers - 1; index++) {
                    shipments.add(releasedWithLocations(OWNER_ID, 50, false));
                }
                CyclicBarrier together = new CyclicBarrier(pickers);
                List<Future<Optional<PickingWorkView>>> starts = new ArrayList<>();
                for (int index = 0; index < pickers; index++) {
                    UUID picker = IdGenerator.nextId();
                    starts.add(executor.submit(() -> {
                        together.await(10, TimeUnit.SECONDS);
                        return start(picker, AccessibleOwners.all());
                    }));
                }

                List<UUID> started = new ArrayList<>();
                for (Future<Optional<PickingWorkView>> start : starts) {
                    start.get(30, TimeUnit.SECONDS)
                            .map(PickingWorkView::shipmentId)
                            .ifPresent(started::add);
                }

                assertThat(started)
                        .as("第 %d 輪：5 張單、6 個人，每張單剛好一個人，多出來的那個人沒有單", round + 1)
                        .containsExactlyInAnyOrderElementsOf(shipments);
                assertThat(jdbcTemplate.queryForObject(
                                "SELECT count(DISTINCT picker_id) FROM outbound_picking_works"
                                        + " WHERE status = 'IN_PROGRESS'",
                                Integer.class))
                        .isEqualTo(pickers - 1);
                clearDatabase();
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("同一個人同時送兩次開始，手上還是只有一張單")
    void aPickerStartingTwiceAtOnceHoldsOneShipment() throws Exception {
        releasedWithLocations(OWNER_ID, 50, false);
        releasedWithLocations(OWNER_ID, 50, false);
        UUID picker = IdGenerator.nextId();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CyclicBarrier together = new CyclicBarrier(2);
            Callable<Optional<PickingWorkView>> start = () -> {
                together.await(10, TimeUnit.SECONDS);
                return start(picker, AccessibleOwners.all());
            };
            Future<Optional<PickingWorkView>> first = executor.submit(start);
            Future<Optional<PickingWorkView>> second = executor.submit(start);

            assertThat(first.get(30, TimeUnit.SECONDS).orElseThrow().pickingWorkId())
                    .isEqualTo(second.get(30, TimeUnit.SECONDS).orElseThrow().pickingWorkId());
        } finally {
            executor.shutdownNow();
        }
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM outbound_picking_works WHERE status = 'IN_PROGRESS'", Integer.class))
                .isOne();
    }

    @Test
    @DisplayName("領單的順序就是出貨頁由上到下的順序；只領得到自己看得到的貨主")
    void claimsInTheOrderTheShipmentsPageShows() {
        UUID low = releasedWithLocations(OWNER_ID, 10, false);
        UUID high = releasedWithLocations(OWNER_ID, 90, false);
        UUID urgent = releasedWithLocations(OTHER_OWNER_ID, 10, false);
        UUID withoutLocations = released(OWNER_ID, 99).shipmentId();
        assertThat(expediteShipmentUsecase.execute(
                        new ExpediteShipmentCommand(urgent, AccessibleOwners.all(), STAFF_ID, "客戶加價急件", NOW)))
                .isTrue();
        List<UUID> shown =
                listReleaseQueueUsecase.list(new ListReleaseQueueQuery(FACILITY_ID, AccessibleOwners.all())).stream()
                        .filter(ReleaseQueueEntry::pickingWorkReady)
                        .map(ReleaseQueueEntry::shipmentId)
                        .toList();
        assertThat(shown).containsExactly(urgent, high, low).doesNotContain(withoutLocations);

        assertThat(start(IdGenerator.nextId(), AccessibleOwners.only(Set.of(OWNER_ID))))
                .as("看不到另一個貨主的急件，領到自己貨主裡排最前面的")
                .hasValueSatisfying(work -> assertThat(work.shipmentId()).isEqualTo(high));
        assertThat(start(IdGenerator.nextId(), AccessibleOwners.all()))
                .hasValueSatisfying(work -> assertThat(work.shipmentId()).isEqualTo(urgent));
        assertThat(start(IdGenerator.nextId(), AccessibleOwners.all()))
                .hasValueSatisfying(work -> assertThat(work.shipmentId()).isEqualTo(low));
        assertThat(start(IdGenerator.nextId(), AccessibleOwners.all()))
                .as("儲位還沒決定的單不能領")
                .isEmpty();
    }

    @Test
    @DisplayName("確認的內容存進資料庫：誰揀的、掃不了的原因；重送不重複計數；揀完後紀錄上有開始與完成的人")
    void storesWhoPickedEachTaskAndCountsAResendOnce() {
        UUID shipmentId = releasedWithLocations(OWNER_ID, 50, true);
        UUID picker = IdGenerator.nextId();
        PickingWorkView work = start(picker, AccessibleOwners.all()).orElseThrow();
        assertThat(work.externalOrderNo()).startsWith("SO-");
        assertThat(work.pickTasks()).hasSize(2);
        PickTaskView dated = work.pickTasks().stream()
                .filter(task -> task.expiryDate() != null)
                .findFirst()
                .orElseThrow();
        PickTaskView other = work.pickTasks().stream()
                .filter(task -> task.expiryDate() == null)
                .findFirst()
                .orElseThrow();

        assertRejected(
                () -> confirmScannedPickUsecase.handle(confirm(picker, dated, LOCATION_ID, "SKU-1", false, null, null)),
                PickingErrorCode.EXPIRY_NOT_CONFIRMED.value());
        assertRejected(
                () -> confirmScannedPickUsecase.handle(
                        confirm(picker, dated, IdGenerator.nextId(), "SKU-1", true, EXPIRY, null)),
                PickingErrorCode.WRONG_LOCATION.value());
        confirmScannedPickUsecase.handle(confirm(picker, dated, LOCATION_ID, "SKU-1", true, EXPIRY, null));
        PickingWorkView resent =
                confirmScannedPickUsecase.handle(confirm(picker, dated, LOCATION_ID, "SKU-1", true, EXPIRY, null));
        assertThat(resent.status()).isEqualTo("IN_PROGRESS");
        assertThat(getCurrentPickingWorkUsecase.find(new GetCurrentPickingWorkQuery(FACILITY_ID, picker)))
                .as("重新整理後接著做")
                .contains(resent);

        PickingWorkView done =
                confirmScannedPickUsecase.handle(confirm(picker, other, null, null, true, null, "儲位標籤破損"));

        assertThat(done.status()).isEqualTo("COMPLETED");
        assertThat(jdbcTemplate.queryForList(
                        "SELECT status || ':' || picked_quantity || ':' || (picked_by = ?) || ':'"
                                + " || coalesce(unscannable_reason, '') FROM outbound_pick_tasks"
                                + " ORDER BY expiry_date NULLS LAST",
                        String.class,
                        picker))
                .containsExactly("PICKED:2:true:", "PICKED:1:true:儲位標籤破損");
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT status FROM outbound_shipments WHERE id = ?", String.class, shipmentId))
                .isEqualTo(ShipmentStatus.PICKED.name());
        assertThat(jdbcTemplate.queryForList(
                        "SELECT type || ':' || (recorded_by = ?) FROM outbound_shipment_records"
                                + " WHERE shipment_id = ? AND type LIKE 'PICK%' ORDER BY id",
                        String.class, picker, shipmentId))
                .containsExactly("PICKING_STARTED:true", "PICKED:true");
        assertThat(getCurrentPickingWorkUsecase.find(new GetCurrentPickingWorkQuery(FACILITY_ID, picker)))
                .isEmpty();
    }

    @Test
    @DisplayName("揀到一半訂單取消：放回頁列出拿走的貨，找到、放回、放不回去都留下紀錄，做完就不再列出")
    void putsBackWhatWasPickedBeforeTheOrderWasCancelled() {
        createPutbackLocation();
        try {
            UUID shipmentId = releasedWithLocations(OWNER_ID, 50, true);
            UUID picker = IdGenerator.nextId();
            PickTaskView dated = start(picker, AccessibleOwners.all()).orElseThrow().pickTasks().stream()
                    .filter(task -> task.expiryDate() != null)
                    .findFirst()
                    .orElseThrow();
            confirmScannedPickUsecase.handle(confirm(picker, dated, LOCATION_ID, "SKU-1", true, EXPIRY, null));

            cancelShipmentUsecase.handle(new CancelShipmentCommand(IdGenerator.nextId(), shipmentId, NOW, "客戶取消"));

            assertThat(getCurrentPickingWorkUsecase.find(new GetCurrentPickingWorkQuery(FACILITY_ID, picker)))
                    .as("回到揀貨畫面時說明這張單已取消")
                    .hasValueSatisfying(
                            work -> assertThat(work.stoppedByCancellation()).isTrue());
            assertThat(putbackWorks(AccessibleOwners.only(Set.of(OTHER_OWNER_ID))))
                    .isEmpty();
            PutbackWorkView work = putbackWorks(AccessibleOwners.all()).getFirst();
            assertThat(work.cancellationReason()).isEqualTo("客戶取消");
            assertThat(work.lines()).singleElement().satisfies(line -> {
                assertThat(line.pickTaskId()).isEqualTo(dated.pickTaskId());
                assertThat(line.pickedQuantity()).isEqualTo(2);
                assertThat(line.foundQuantity()).isNull();
                assertThat(line.pickedBy()).isEqualTo(picker);
            });

            confirmGoodsFoundUsecase.handle(new ConfirmGoodsFoundCommand(
                    work.putbackWorkId(),
                    AccessibleOwners.all(),
                    STAFF_ID,
                    List.of(new FoundGoods(dated.pickTaskId(), 2, null)),
                    NOW));
            assertThat(getCurrentPickingWorkUsecase.find(new GetCurrentPickingWorkQuery(FACILITY_ID, picker)))
                    .isEmpty();
            PutBackGoodsCommand putback = new PutBackGoodsCommand(
                    work.putbackWorkId(),
                    AccessibleOwners.all(),
                    STAFF_ID,
                    IdGenerator.nextId(),
                    dated.pickTaskId(),
                    LOCATION_ID,
                    null,
                    1,
                    "條碼破損",
                    NOW);
            putBackGoodsUsecase.handle(putback);
            assertThat(putBackGoodsUsecase.handle(putback).lines().getFirst().putBackQuantity())
                    .as("重送不重複計數")
                    .isOne();
            reportUnreturnedGoodsUsecase.handle(new ReportUnreturnedGoodsCommand(
                    work.putbackWorkId(),
                    AccessibleOwners.all(),
                    STAFF_ID,
                    IdGenerator.nextId(),
                    dated.pickTaskId(),
                    1,
                    "外盒破了",
                    NOW));

            assertThat(putbackWorks(AccessibleOwners.all())).isEmpty();
            assertThat(jdbcTemplate.queryForList(
                            "SELECT type || ':' || quantity || ':' || coalesce(reason, unscannable_reason, '')"
                                    + " FROM outbound_putback_records WHERE recorded_by = ? ORDER BY id",
                            String.class,
                            STAFF_ID))
                    .containsExactly("FOUND:2:", "PUT_BACK:1:條碼破損", "UNRETURNED:1:外盒破了");
            assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM outbound_putback_records"))
                    .isInstanceOf(DataAccessException.class);
            assertThat(jdbcTemplate.queryForList(
                            "SELECT type FROM outbound_shipment_records WHERE shipment_id = ? ORDER BY id DESC LIMIT 4",
                            String.class,
                            shipmentId))
                    .containsExactly("GOODS_PUT_BACK", "CANCELLED", "GOODS_FOUND", "CANCELLATION_STARTED");
        } finally {
            removePutbackLocation();
        }
    }

    private void createPutbackLocation() {
        jdbcTemplate.update("INSERT INTO facilities (id, code, name) VALUES (?, 'WH-PUTBACK', '放回測試倉')", FACILITY_ID);
        jdbcTemplate.update(
                "INSERT INTO stock_locations (id, facility_id, code, name, usage) VALUES (?, ?, 'WH-PUTBACK/A', 'A', 'INTERNAL')",
                LOCATION_ID,
                FACILITY_ID);
    }

    private void removePutbackLocation() {
        jdbcTemplate.update("DELETE FROM stock_locations WHERE id = ?", LOCATION_ID);
        jdbcTemplate.update("DELETE FROM facilities WHERE id = ?", FACILITY_ID);
    }

    @Test
    @DisplayName("兩個人同時回報找到的數量、同時放回同一筆，都只有一個成功，不會放回超過揀走的；重複多輪結果都一樣")
    void twoPeoplePuttingBackTheSameGoodsLeaveOneWinner() throws Exception {
        createPutbackLocation();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 8; round++) {
                UUID shipmentId = releasedWithLocations(OWNER_ID, 50, true);
                UUID picker = IdGenerator.nextId();
                PickTaskView dated = start(picker, AccessibleOwners.all()).orElseThrow().pickTasks().stream()
                        .filter(task -> task.expiryDate() != null)
                        .findFirst()
                        .orElseThrow();
                confirmScannedPickUsecase.handle(confirm(picker, dated, LOCATION_ID, "SKU-1", true, EXPIRY, null));
                cancelShipmentUsecase.handle(new CancelShipmentCommand(IdGenerator.nextId(), shipmentId, NOW, "客戶取消"));
                UUID workId = putbackWorks(AccessibleOwners.all()).getFirst().putbackWorkId();

                assertThat(rejectionsOfRace(
                                executor,
                                List.of(
                                        () -> confirmGoodsFoundUsecase.handle(found(workId, dated, 2, null)),
                                        () -> confirmGoodsFoundUsecase.handle(found(workId, dated, 1, "少一件")))))
                        .as("第 %d 輪：回報的數量不同，後到的那一個被擋下", round + 1)
                        .containsExactly(PutbackErrorCode.ALREADY_FOUND.value());
                int foundQuantity = putbackWorks(AccessibleOwners.all())
                        .getFirst()
                        .lines()
                        .getFirst()
                        .foundQuantity();

                assertThat(rejectionsOfRace(
                                executor,
                                List.of(
                                        () -> putBackGoodsUsecase.handle(putBackAll(workId, dated, foundQuantity)),
                                        () -> putBackGoodsUsecase.handle(putBackAll(workId, dated, foundQuantity)))))
                        .as("第 %d 輪：已經放回的不能再放一次", round + 1)
                        .hasSize(1);
                assertThat(jdbcTemplate.queryForObject(
                                "SELECT sum(quantity) FROM outbound_putback_records WHERE type = 'PUT_BACK'",
                                Integer.class))
                        .isEqualTo(foundQuantity);
                clearDatabase();
            }
        } finally {
            executor.shutdownNow();
            clearDatabase();
            removePutbackLocation();
        }
    }

    private static List<String> rejectionsOfRace(ExecutorService executor, List<Callable<PutbackWorkView>> attempts)
            throws Exception {
        CyclicBarrier together = new CyclicBarrier(attempts.size());
        List<Future<PutbackWorkView>> running = new ArrayList<>();
        for (Callable<PutbackWorkView> attempt : attempts) {
            running.add(executor.submit(() -> {
                together.await(10, TimeUnit.SECONDS);
                return attempt.call();
            }));
        }
        List<String> rejections = new ArrayList<>();
        for (Future<PutbackWorkView> attempt : running) {
            try {
                attempt.get(30, TimeUnit.SECONDS);
            } catch (ExecutionException exception) {
                assertThat(exception.getCause()).isInstanceOf(BusinessException.class);
                rejections.add(
                        ((BusinessException) exception.getCause()).errorCode().value());
            }
        }
        return rejections;
    }

    private static ConfirmGoodsFoundCommand found(UUID workId, PickTaskView task, int quantity, String reason) {
        return new ConfirmGoodsFoundCommand(
                workId,
                AccessibleOwners.all(),
                STAFF_ID,
                List.of(new FoundGoods(task.pickTaskId(), quantity, reason)),
                NOW);
    }

    private static PutBackGoodsCommand putBackAll(UUID workId, PickTaskView task, int quantity) {
        return new PutBackGoodsCommand(
                workId,
                AccessibleOwners.all(),
                STAFF_ID,
                IdGenerator.nextId(),
                task.pickTaskId(),
                LOCATION_ID,
                "SKU-1",
                quantity,
                null,
                NOW);
    }

    private List<PutbackWorkView> putbackWorks(AccessibleOwners owners) {
        return listPutbackWorksUsecase.list(new ListPutbackWorksQuery(FACILITY_ID, owners));
    }

    @Test
    @DisplayName("出貨頁看得到誰在揀、揀到第幾筆；開始揀以後不能收回")
    void theShipmentsPageShowsWhoIsPickingAndHowFar() {
        UUID shipmentId = releasedWithLocations(OWNER_ID, 50, true);
        UUID picker = IdGenerator.nextId();
        PickingWorkView work = start(picker, AccessibleOwners.all()).orElseThrow();
        PickTaskView dated = work.pickTasks().stream()
                .filter(task -> task.expiryDate() != null)
                .findFirst()
                .orElseThrow();
        confirmScannedPickUsecase.handle(confirm(picker, dated, LOCATION_ID, "SKU-1", true, EXPIRY, null));

        assertThat(listReleaseQueueUsecase.list(new ListReleaseQueueQuery(FACILITY_ID, AccessibleOwners.all())))
                .singleElement()
                .satisfies(entry -> {
                    assertThat(entry.shipmentId()).isEqualTo(shipmentId);
                    assertThat(entry.status()).isEqualTo(ShipmentStatus.PICKING);
                    assertThat(entry.pickingWorkId()).isEqualTo(work.pickingWorkId());
                    assertThat(entry.pickerId()).isEqualTo(picker);
                    assertThat(entry.pickingStartedAt()).isEqualTo(NOW);
                    assertThat(entry.pickTaskCount()).isEqualTo(2);
                    assertThat(entry.confirmedPickTaskCount()).isEqualTo(1);
                });
        assertThatThrownBy(() -> unreleaseShipmentUsecase.execute(
                        new UnreleaseShipmentCommand(shipmentId, AccessibleOwners.all(), STAFF_ID, "太晚了", NOW)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("接手要寫原因並留下紀錄，可以不只一次；手上有單的人不能接手")
    void takingOverLeavesARecordEachTime() {
        UUID shipmentId = releasedWithLocations(OWNER_ID, 50, false);
        releasedWithLocations(OWNER_ID, 40, false);
        UUID ann = IdGenerator.nextId();
        UUID ben = IdGenerator.nextId();
        UUID cat = IdGenerator.nextId();
        PickingWorkView work = start(ann, AccessibleOwners.all()).orElseThrow();
        start(ben, AccessibleOwners.all());

        assertRejected(
                () -> takeOverPickingWorkUsecase.execute(
                        new TakeOverPickingWorkCommand(work.pickingWorkId(), AccessibleOwners.all(), ben, "換班")),
                PickingProcessErrorCode.PICKER_HAS_UNFINISHED_WORK.value());
        assertThat(takeOverPickingWorkUsecase.execute(
                        new TakeOverPickingWorkCommand(work.pickingWorkId(), AccessibleOwners.all(), cat, "安下班了")))
                .isTrue();
        assertThat(takeOverPickingWorkUsecase.execute(
                        new TakeOverPickingWorkCommand(work.pickingWorkId(), AccessibleOwners.all(), ann, "安回來了")))
                .isTrue();

        assertThat(jdbcTemplate.queryForList(
                        "SELECT reason FROM outbound_shipment_records"
                                + " WHERE shipment_id = ? AND type = 'PICKING_TAKEN_OVER' ORDER BY id",
                        String.class,
                        shipmentId))
                .containsExactly("安下班了", "安回來了");
        assertRejected(
                () -> confirmScannedPickUsecase.handle(
                        confirm(cat, work.pickTasks().getFirst(), LOCATION_ID, "SKU-1", false, null, null)),
                PickingErrorCode.HELD_BY_ANOTHER_PICKER.value());
        assertThat(getCurrentPickingWorkUsecase.find(new GetCurrentPickingWorkQuery(FACILITY_ID, ann)))
                .hasValueSatisfying(
                        current -> assertThat(current.pickingWorkId()).isEqualTo(work.pickingWorkId()));
    }

    @Test
    @DisplayName("缺貨：停下後可以領下一張；補到貨後由別人只揀缺的，改派到同一格也可以；紀錄寫得出經過")
    void pausesForMissingGoodsAndResumesAfterReplenishment() {
        UUID shipmentId = releasedWithLocations(OWNER_ID, 50, true);
        UUID nextShipmentId = releasedWithLocations(OWNER_ID, 40, false);
        UUID ann = IdGenerator.nextId();
        UUID ben = IdGenerator.nextId();
        PickingWorkView work = start(ann, AccessibleOwners.all()).orElseThrow();
        PickTaskView dated = taskWith(work, EXPIRY);
        PickTaskView undated = taskWith(work, null);
        confirmScannedPickUsecase.handle(confirm(ann, undated, LOCATION_ID, "SKU-1", true, null, null));
        confirmScannedPickUsecase.handle(shortOf(ann, dated, 0));
        assertThat(jdbcTemplate.queryForList(
                        "SELECT payload::jsonb ->> 'shortQuantity' FROM event_outbox"
                                + " WHERE type = 'PickShortageReportedIntegrationEvent'",
                        String.class))
                .as("請庫存停用那一格並找別格的貨")
                .containsExactly("2");

        markPickShortageWaitingUsecase.handle(new MarkPickShortageWaitingCommand(dated.pickTaskId()));
        assertRejected(
                () -> pausePickingWorkUsecase.execute(pause(work, ann, " ")),
                PickingErrorCode.HOLDING_PLACE_REQUIRED.value());
        assertThat(pausePickingWorkUsecase.execute(pause(work, ann, "暫放架 3"))).isTrue();
        assertThat(pausePickingWorkUsecase.execute(pause(work, ann, "暫放架 3"))).isFalse();

        assertThat(listReleaseQueueUsecase.list(new ListReleaseQueueQuery(FACILITY_ID, AccessibleOwners.all())))
                .filteredOn(entry -> entry.shipmentId().equals(shipmentId))
                .singleElement()
                .satisfies(entry -> {
                    assertThat(entry.status()).isEqualTo(ShipmentStatus.PICKING);
                    assertThat(entry.shortUnitCount()).isEqualTo(2);
                    assertThat(entry.waitingForStock()).isTrue();
                    assertThat(entry.holdingPlace()).isEqualTo("暫放架 3");
                    assertThat(entry.pickerId()).isNull();
                });
        assertThat(start(ann, AccessibleOwners.all()))
                .as("停住的單還沒補到貨，領到的是下一張")
                .hasValueSatisfying(next -> assertThat(next.shipmentId()).isEqualTo(nextShipmentId));
        assertThat(start(ben, AccessibleOwners.all())).isEmpty();
        assertRejected(
                () -> takeOverPickingWorkUsecase.execute(
                        new TakeOverPickingWorkCommand(work.pickingWorkId(), AccessibleOwners.all(), ben, "我來")),
                PickingErrorCode.PAUSED.value());

        // 補到的貨剛好和已經揀過的那一筆同一格、同效期。
        ReassignPickShortageCommand replenished = new ReassignPickShortageCommand(
                dated.pickTaskId(), List.of(new ReassignPickShortageCommand.Pick(LOCATION_ID, 2, null, false)));
        reassignPickShortageUsecase.handle(replenished);
        reassignPickShortageUsecase.handle(replenished);

        PickingWorkView resumed = start(ben, AccessibleOwners.all()).orElseThrow();
        assertThat(resumed.shipmentId()).isEqualTo(shipmentId);
        assertThat(resumed.holdingPlace()).isEqualTo("暫放架 3");
        PickTaskView missing = resumed.pickTasks().stream()
                .filter(task -> task.status().equals("PENDING"))
                .reduce((left, right) -> {
                    throw new AssertionError("只揀缺的那一筆");
                })
                .orElseThrow();
        assertThat(missing.requestedQuantity()).isEqualTo(2);
        assertThat(confirmScannedPickUsecase
                        .handle(confirm(ben, missing, LOCATION_ID, "SKU-1", false, null, null))
                        .status())
                .isEqualTo("COMPLETED");

        assertThat(jdbcTemplate.queryForObject(
                        "SELECT status FROM outbound_shipments WHERE id = ?", String.class, shipmentId))
                .isEqualTo(ShipmentStatus.PICKED.name());
        assertThat(jdbcTemplate.queryForList(
                        "SELECT type || coalesce(':' || reason, '') FROM outbound_shipment_records"
                                + " WHERE shipment_id = ? AND type LIKE 'PICK%' ORDER BY id",
                        String.class, shipmentId))
                .containsExactly(
                        "PICKING_STARTED", "PICK_NOT_FOUND", "PICKING_PAUSED:暫放架 3", "PICKING_RESUMED", "PICKED");
    }

    @Test
    @DisplayName("停住的單取消：放回的人看得到已揀的貨放在哪裡；之後才到的補貨不再加進來")
    void cancellingAPausedShipmentTellsWhereItsGoodsAre() {
        UUID shipmentId = releasedWithLocations(OWNER_ID, 50, true);
        UUID picker = IdGenerator.nextId();
        PickingWorkView work = start(picker, AccessibleOwners.all()).orElseThrow();
        PickTaskView dated = taskWith(work, EXPIRY);
        confirmScannedPickUsecase.handle(confirm(picker, taskWith(work, null), LOCATION_ID, "SKU-1", true, null, null));
        confirmScannedPickUsecase.handle(shortOf(picker, dated, 0));
        pausePickingWorkUsecase.execute(pause(work, picker, "暫放架 3"));

        cancelShipmentUsecase.handle(new CancelShipmentCommand(IdGenerator.nextId(), shipmentId, NOW, "客戶不要了"));

        assertThat(putbackWorks(AccessibleOwners.all())).singleElement().satisfies(putback -> {
            assertThat(putback.holdingPlace()).isEqualTo("暫放架 3");
            assertThat(putback.lines())
                    .as("一件都沒拿到的那一筆不用放回")
                    .singleElement()
                    .satisfies(line -> assertThat(line.pickedQuantity()).isOne());
        });
        reassignPickShortageUsecase.handle(new ReassignPickShortageCommand(
                dated.pickTaskId(), List.of(new ReassignPickShortageCommand.Pick(LOCATION_ID, 2, EXPIRY, false))));
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM outbound_pick_tasks", Integer.class))
                .isEqualTo(2);
        assertThat(start(IdGenerator.nextId(), AccessibleOwners.all())).isEmpty();
    }

    private static PickTaskView taskWith(PickingWorkView work, LocalDate expiryDate) {
        return work.pickTasks().stream()
                .filter(task -> java.util.Objects.equals(task.expiryDate(), expiryDate))
                .findFirst()
                .orElseThrow();
    }

    private static ConfirmScannedPickCommand shortOf(UUID picker, PickTaskView task, int quantity) {
        return new ConfirmScannedPickCommand(
                task.pickTaskId(),
                AccessibleOwners.all(),
                picker,
                LOCATION_ID,
                quantity == 0 ? null : "SKU-1",
                quantity,
                quantity > 0 && task.mixedExpiry(),
                task.expiryDate(),
                null,
                PickShortageReason.NOT_FOUND,
                NOW.plusSeconds(60));
    }

    private static PausePickingWorkCommand pause(PickingWorkView work, UUID picker, String holdingPlace) {
        return new PausePickingWorkCommand(work.pickingWorkId(), AccessibleOwners.all(), picker, holdingPlace);
    }

    private Optional<PickingWorkView> start(UUID picker, AccessibleOwners owners) {
        return startNextPickingWorkUsecase.handle(new StartNextPickingWorkCommand(FACILITY_ID, owners, picker, NOW));
    }

    private static ConfirmScannedPickCommand confirm(
            UUID picker,
            PickTaskView task,
            UUID scannedLocationId,
            String scannedSkuCode,
            boolean expiryConfirmed,
            LocalDate confirmedExpiryDate,
            String unscannableReason) {
        return new ConfirmScannedPickCommand(
                task.pickTaskId(),
                AccessibleOwners.all(),
                picker,
                scannedLocationId,
                scannedSkuCode,
                task.requestedQuantity(),
                expiryConfirmed,
                confirmedExpiryDate,
                unscannableReason,
                null,
                NOW.plusSeconds(60));
    }

    private static void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, String code) {
        assertThatThrownBy(action)
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.errorCode().value()).isEqualTo(code));
    }

    /** @param twoExpiries 同一個儲位拿兩種效期（一種有日期、一種沒有），都要確認效期 */
    private UUID releasedWithLocations(UUID ownerId, int releasePriority, boolean twoExpiries) {
        Released released = released(ownerId, releasePriority);
        List<CreatePickingWorkCommand.Pick> picks = twoExpiries
                ? List.of(
                        new CreatePickingWorkCommand.Pick(
                                released.orderLineId(), released.moveId(), "SKU-1", LOCATION_ID, 2, EXPIRY, true),
                        new CreatePickingWorkCommand.Pick(
                                released.orderLineId(), released.moveId(), "SKU-1", LOCATION_ID, 1, null, true))
                : List.of(new CreatePickingWorkCommand.Pick(
                        released.orderLineId(), released.moveId(), "SKU-1", LOCATION_ID, 3));
        createPickingWorkUsecase.execute(
                new CreatePickingWorkCommand(released.stockOperationId(), released.waveId(), picks));
        return released.shipmentId();
    }

    private Released released(UUID ownerId, int releasePriority) {
        Released released = new Released(
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                IdGenerator.nextId());
        createShipmentUsecase.handle(new CreateShipmentCommand(
                released.shipmentId(),
                released.stockOperationId(),
                IdGenerator.nextId(),
                ownerId,
                FACILITY_ID,
                List.of(new MovementLine(released.orderLineId(), released.moveId(), "SKU-1", 3)),
                NOW.plusSeconds(3600),
                releasePriority,
                NOW));
        releaseWaveUsecase.handle(new ReleaseWaveCommand(
                released.waveId(), FACILITY_ID, null, null, List.of(released.shipmentId()), NOW, STAFF_ID));
        return released;
    }

    private record Released(UUID shipmentId, UUID stockOperationId, UUID orderLineId, UUID moveId, UUID waveId) {}
}

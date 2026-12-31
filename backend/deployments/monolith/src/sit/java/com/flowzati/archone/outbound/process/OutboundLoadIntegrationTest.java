package com.flowzati.archone.outbound.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.BusinessException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.loading.application.enums.OutboundLoadErrorCode;
import com.flowzati.archone.outbound.loading.application.invocation.ChangeOutboundLoadCommand;
import com.flowzati.archone.outbound.loading.application.invocation.CreateDockDoorCommand;
import com.flowzati.archone.outbound.loading.application.invocation.OpenOutboundLoadCommand;
import com.flowzati.archone.outbound.loading.application.invocation.UpdateDockDoorCommand;
import com.flowzati.archone.outbound.loading.application.result.OutboundLoadRecordView;
import com.flowzati.archone.outbound.loading.application.usecase.ChangeOutboundLoadUsecase;
import com.flowzati.archone.outbound.loading.application.usecase.CreateDockDoorUsecase;
import com.flowzati.archone.outbound.loading.application.usecase.ListOutboundLoadRecordsUsecase;
import com.flowzati.archone.outbound.loading.application.usecase.OpenOutboundLoadUsecase;
import com.flowzati.archone.outbound.loading.application.usecase.UpdateDockDoorUsecase;
import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadRecordType;
import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorDetails;
import com.flowzati.archone.outbound.loading.domain.valueobject.OutboundLoadDetails;
import com.flowzati.archone.outbound.packing.application.result.CartonRecordView;
import com.flowzati.archone.outbound.packing.domain.enums.CartonRecordType;
import com.flowzati.archone.outbound.picking.application.invocation.ConfirmPickCommand;
import com.flowzati.archone.outbound.picking.application.invocation.StartPickingWorkCommand;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.application.usecase.ConfirmPickUsecase;
import com.flowzati.archone.outbound.picking.application.usecase.StartPickingWorkUsecase;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.process.application.enums.CartonStagingErrorCode;
import com.flowzati.archone.outbound.process.application.enums.LoadShipmentErrorCode;
import com.flowzati.archone.outbound.process.application.enums.LoadShipmentProgress;
import com.flowzati.archone.outbound.process.application.invocation.AddShipmentsToLoadCommand;
import com.flowzati.archone.outbound.process.application.invocation.CompletePackingCommand;
import com.flowzati.archone.outbound.process.application.invocation.CreatePickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.GetCartonStagingQuery;
import com.flowzati.archone.outbound.process.application.invocation.PackCartonsCommand;
import com.flowzati.archone.outbound.process.application.invocation.RemoveCartonsCommand;
import com.flowzati.archone.outbound.process.application.invocation.RemoveShipmentFromLoadCommand;
import com.flowzati.archone.outbound.process.application.invocation.StageCartonCommand;
import com.flowzati.archone.outbound.process.application.invocation.StartPackingCommand;
import com.flowzati.archone.outbound.process.application.result.AddShipmentsToLoadResult;
import com.flowzati.archone.outbound.process.application.result.CartonStagingView;
import com.flowzati.archone.outbound.process.application.result.OutboundLoadView;
import com.flowzati.archone.outbound.process.application.result.PackingView;
import com.flowzati.archone.outbound.process.application.usecase.AddShipmentsToLoadUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CompletePackingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CreatePickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.GetCartonStagingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ListCartonRecordsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ListOutboundLoadsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.PackCartonsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.RemoveCartonsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.RemoveShipmentFromLoadUsecase;
import com.flowzati.archone.outbound.process.application.usecase.StageCartonUsecase;
import com.flowzati.archone.outbound.process.application.usecase.StartPackingUsecase;
import com.flowzati.archone.outbound.settings.application.invocation.UpdateOutboundSettingsCommand;
import com.flowzati.archone.outbound.settings.application.usecase.UpdateOutboundSettingsUsecase;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettings;
import com.flowzati.archone.outbound.shipment.application.invocation.CancelShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.CompleteShipmentCancellationCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.ListReleaseQueueQuery;
import com.flowzati.archone.outbound.shipment.application.invocation.MovementLine;
import com.flowzati.archone.outbound.shipment.application.result.ReleaseQueueEntry;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentOrderSource;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentOrderSourceStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CancelShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.CompleteShipmentCancellationUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.ListReleaseQueueUsecase;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.wave.application.invocation.ReleaseWaveCommand;
import com.flowzati.archone.outbound.wave.application.usecase.ReleaseWaveUsecase;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import com.flowzati.archone.testsupport.SitDatabase;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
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

/** 班車與集貨在真的資料庫上：排單、掃門口、換門口、同時掃最後兩箱、取消後門口還有箱子。 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
class OutboundLoadIntegrationTest {

    private static final Instant NOW = PostgreSQLTestConfiguration.NOW;
    private static final Instant DEPARTURE = NOW.plusSeconds(7200);
    private static final UUID FACILITY_ID = IdGenerator.nextId();
    private static final UUID OWNER_ID = IdGenerator.nextId();
    private static final UUID STAFF_ID = IdGenerator.nextId();
    private static final UUID SUPERVISOR_ID = IdGenerator.nextId();
    private static final UUID LOCATION_ID = IdGenerator.nextId();
    private static final String SKU = "SKU-1";

    @Autowired
    private ChangeOutboundLoadUsecase changeOutboundLoadUsecase;

    @Autowired
    private CreateDockDoorUsecase createDockDoorUsecase;

    @Autowired
    private ListOutboundLoadRecordsUsecase listOutboundLoadRecordsUsecase;

    @Autowired
    private OpenOutboundLoadUsecase openOutboundLoadUsecase;

    @Autowired
    private UpdateDockDoorUsecase updateDockDoorUsecase;

    @Autowired
    private ConfirmPickUsecase confirmPickUsecase;

    @Autowired
    private StartPickingWorkUsecase startPickingWorkUsecase;

    @Autowired
    private AddShipmentsToLoadUsecase addShipmentsToLoadUsecase;

    @Autowired
    private CompletePackingUsecase completePackingUsecase;

    @Autowired
    private CreatePickingWorkUsecase createPickingWorkUsecase;

    @Autowired
    private GetCartonStagingUsecase getCartonStagingUsecase;

    @Autowired
    private ListCartonRecordsUsecase listCartonRecordsUsecase;

    @Autowired
    private ListOutboundLoadsUsecase listOutboundLoadsUsecase;

    @Autowired
    private PackCartonsUsecase packCartonsUsecase;

    @Autowired
    private RemoveCartonsUsecase removeCartonsUsecase;

    @Autowired
    private RemoveShipmentFromLoadUsecase removeShipmentFromLoadUsecase;

    @Autowired
    private StageCartonUsecase stageCartonUsecase;

    @Autowired
    private StartPackingUsecase startPackingUsecase;

    @Autowired
    private UpdateOutboundSettingsUsecase updateOutboundSettingsUsecase;

    @Autowired
    private CancelShipmentUsecase cancelShipmentUsecase;

    @Autowired
    private CompleteShipmentCancellationUsecase completeShipmentCancellationUsecase;

    @Autowired
    private CreateShipmentUsecase createShipmentUsecase;

    @Autowired
    private ListReleaseQueueUsecase listReleaseQueueUsecase;

    @Autowired
    private ReleaseWaveUsecase releaseWaveUsecase;

    @Autowired
    private PickingWorkStore pickingWorkStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** 這裡的出貨單沒有對應的訂單；怎麼送由每個測試指定。 */
    @MockitoBean
    private ShipmentOrderSourceStore shipmentOrderSourceStore;

    /** 接下來建立的出貨單交給哪一家物流商；{@code null} 表示用自己的車。 */
    private UUID nextCarrierId;

    private UUID door1;
    private UUID door2;

    @BeforeEach
    void setUp() {
        when(shipmentOrderSourceStore.findByOrderId(any()))
                .thenAnswer(call -> Optional.of(new ShipmentOrderSource(
                        "SO-" + call.getArgument(0),
                        nextCarrierId == null ? DeliveryMethod.OWN_FLEET : DeliveryMethod.CARRIER,
                        nextCarrierId,
                        "100",
                        "台北市測試路 1 號")));
        jdbcTemplate.update("INSERT INTO facilities (id, code, name) VALUES (?, 'WH-LOAD', '班車測試倉')", FACILITY_ID);
        door1 = dockDoor("DOOR-1");
        door2 = dockDoor("DOOR-2");
    }

    @AfterEach
    void clearDatabase() {
        SitDatabase.clear(jdbcTemplate);
    }

    @Test
    @DisplayName("還沒包就排進班車；掃錯門口被擋下，少一箱不算已集貨，最後一箱到了才算，並記下是誰")
    void stagesAShipmentOnceEveryCartonIsAtTheDoor() {
        UUID loadId = openLoad(null, door1);
        Picked picked = createdShipment();
        assertThat(add(loadId, picked).addedShipmentIds()).containsExactly(picked.shipmentId());
        assertThat(progress(picked)).isEqualTo(LoadShipmentProgress.NOT_PACKED);
        assertThat(queue()).extracting(ReleaseQueueEntry::loadId).containsExactly(loadId);

        releaseAndPick(picked);
        List<String> cartonNos = pack(picked);
        assertThat(progress(picked)).isEqualTo(LoadShipmentProgress.NOT_AT_DOOR);

        String first = cartonNos.getFirst();
        String second = cartonNos.getLast();
        CartonStagingView told =
                getCartonStagingUsecase.get(new GetCartonStagingQuery(FACILITY_ID, second, AccessibleOwners.all()));
        assertThat(told)
                .extracting(
                        CartonStagingView::dockDoorId, CartonStagingView::sequenceNo, CartonStagingView::cartonCount)
                .containsExactly(door1, 2, 2);
        assertRejected(() -> stage(first, door2), CartonStagingErrorCode.WRONG_DOCK_DOOR.value());

        assertThat(stage(first, door1).allAtDoor()).isFalse();
        assertThat(shipmentStatus(picked)).isEqualTo("PACKED");
        assertThat(progress(picked)).isEqualTo(LoadShipmentProgress.NOT_AT_DOOR);

        assertThat(stage(second, door1).allAtDoor()).isTrue();
        assertThat(stage(second, door1).allAtDoor()).as("再掃一次結果相同").isTrue();
        assertThat(shipmentStatus(picked)).isEqualTo("STAGED");
        assertThat(progress(picked)).isEqualTo(LoadShipmentProgress.AT_DOOR);
        assertThat(jdbcTemplate.queryForList(
                        "SELECT recorded_by FROM outbound_shipment_records WHERE shipment_id = ? AND type = 'STAGED'",
                        UUID.class,
                        picked.shipmentId()))
                .containsExactly(STAFF_ID);
        assertThat(cartonRecords(second))
                .extracting(CartonRecordView::type, CartonRecordView::dockDoorCode, CartonRecordView::userId)
                .containsExactly(
                        tuple(CartonRecordType.PACKED, null, STAFF_ID),
                        tuple(CartonRecordType.STAGED, "DOOR-1", STAFF_ID));
    }

    @Test
    @DisplayName("換門要寫原因；之後的箱子掃新的門口，已經在舊門口的要搬過去再掃，全部到新門口才算已集貨")
    void changingTheDoorSendsEveryCartonToTheNewDoor() {
        UUID loadId = openLoad(null, door1);
        Picked picked = createdShipment();
        add(loadId, picked);
        releaseAndPick(picked);
        List<String> cartonNos = pack(picked);
        stage(cartonNos.getFirst(), door1);

        assertThat(change(loadId, door1, DEPARTURE, "沒有變")).isFalse();
        assertThat(change(loadId, door2, DEPARTURE.plusSeconds(1800), "一號門鐵捲門故障"))
                .isTrue();

        assertRejected(() -> stage(cartonNos.getLast(), door1), CartonStagingErrorCode.WRONG_DOCK_DOOR.value());
        assertThat(stage(cartonNos.getLast(), door2).allAtDoor()).as("另一箱還在舊門口").isFalse();
        assertThat(shipmentStatus(picked)).isEqualTo("PACKED");
        assertThat(onLoad(picked).occupiedDockDoorCodes()).containsExactly("DOOR-1", "DOOR-2");

        assertThat(stage(cartonNos.getFirst(), door2).allAtDoor()).isTrue();
        assertThat(shipmentStatus(picked)).isEqualTo("STAGED");
        assertThat(cartonRecords(cartonNos.getFirst()).getLast())
                .extracting(CartonRecordView::dockDoorCodeBefore, CartonRecordView::dockDoorCode)
                .containsExactly("DOOR-1", "DOOR-2");
        assertThat(records(loadId).getFirst())
                .extracting(
                        OutboundLoadRecordView::type,
                        OutboundLoadRecordView::dockDoorCodeBefore,
                        OutboundLoadRecordView::dockDoorCode,
                        OutboundLoadRecordView::plannedDepartureAtBefore,
                        OutboundLoadRecordView::plannedDepartureAt,
                        OutboundLoadRecordView::reason,
                        OutboundLoadRecordView::userId)
                .containsExactly(
                        OutboundLoadRecordType.CHANGED,
                        "DOOR-1",
                        "DOOR-2",
                        DEPARTURE,
                        DEPARTURE.plusSeconds(1800),
                        "一號門鐵捲門故障",
                        SUPERVISOR_ID);
    }

    @Test
    @DisplayName("兩個人同時掃最後兩箱，出貨單一定會變成已集貨，而且只記一次；重複多輪結果都一樣")
    void twoPeopleScanningTheLastTwoCartonsAlwaysStageTheShipment() throws Exception {
        UUID loadId = openLoad(null, door1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 8; round++) {
                Picked picked = createdShipment();
                add(loadId, picked);
                releaseAndPick(picked);
                CyclicBarrier together = new CyclicBarrier(2);
                List<Future<CartonStagingView>> scans = pack(picked).stream()
                        .map(cartonNo -> executor.submit(() -> {
                            together.await(10, TimeUnit.SECONDS);
                            return stage(cartonNo, door1);
                        }))
                        .toList();
                for (Future<CartonStagingView> scan : scans) {
                    scan.get(30, TimeUnit.SECONDS);
                }
                assertThat(shipmentStatus(picked)).as("第 %d 輪", round + 1).isEqualTo("STAGED");
                assertThat(count("outbound_shipment_records WHERE type = 'STAGED' AND shipment_id = '"
                                + picked.shipmentId() + "'"))
                        .isOne();
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("物流商和這班車不同不能加入；已經在別班車上的略過；移出要寫原因，之後可以排到別班車")
    void aShipmentIsOnOneMatchingLoadAtATime() {
        UUID carrierId = carrier();
        UUID carrierLoad = openLoad(carrierId, door1);
        UUID ownFleetLoad = openLoad(null, door1);
        UUID laterLoad = openLoad(null, door2);
        Picked ownFleet = createdShipment();
        nextCarrierId = carrierId;
        Picked byCarrier = createdShipment();

        assertRejected(() -> add(carrierLoad, ownFleet), LoadShipmentErrorCode.DELIVERY_MISMATCH.value());
        assertThat(add(carrierLoad, byCarrier).addedShipmentIds()).containsExactly(byCarrier.shipmentId());
        add(ownFleetLoad, ownFleet);
        assertThat(add(ownFleetLoad, ownFleet).addedShipmentIds())
                .as("重送時已經在這班車上")
                .containsExactly(ownFleet.shipmentId());
        assertThat(records(ownFleetLoad))
                .extracting(OutboundLoadRecordView::type)
                .as("重送不多留紀錄")
                .containsExactly(OutboundLoadRecordType.SHIPMENT_ADDED, OutboundLoadRecordType.OPENED);

        nextCarrierId = null;
        Picked another = createdShipment();
        AddShipmentsToLoadResult mixed = add(laterLoad, ownFleet, another);
        assertThat(mixed.addedShipmentIds()).containsExactly(another.shipmentId());
        assertThat(mixed.skippedShipmentIds()).containsExactly(ownFleet.shipmentId());
        assertRejected(() -> add(laterLoad, ownFleet), LoadShipmentErrorCode.NO_ADDABLE_SHIPMENT.value());
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "INSERT INTO outbound_load_shipments (shipment_id, load_id) VALUES (?, ?)",
                        ownFleet.shipmentId(),
                        laterLoad))
                .as("資料庫自己也擋")
                .isInstanceOf(DataAccessException.class);

        assertRejected(() -> remove(laterLoad, ownFleet, "排錯車"), LoadShipmentErrorCode.SHIPMENT_NOT_ON_LOAD.value());
        remove(ownFleetLoad, ownFleet, "排錯車");
        assertThat(records(ownFleetLoad).getFirst())
                .extracting(
                        OutboundLoadRecordView::type,
                        OutboundLoadRecordView::externalOrderNo,
                        OutboundLoadRecordView::reason)
                .containsExactly(OutboundLoadRecordType.SHIPMENT_REMOVED, "SO-" + ownFleet.orderId(), "排錯車");
        assertThat(add(laterLoad, ownFleet).addedShipmentIds()).containsExactly(ownFleet.shipmentId());
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM outbound_load_records"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    @DisplayName("有箱子到門口的單不能移出；訂單取消後，門口還有箱子的單留在班車上提醒，拿走後才移出；沒有箱子的直接不列")
    void cancelledShipmentsStayVisibleWhileTheirCartonsAreAtTheDoor() {
        UUID loadId = openLoad(null, door1);
        Picked staged = createdShipment();
        Picked untouched = createdShipment();
        add(loadId, staged, untouched);
        releaseAndPick(staged);
        List<String> cartonNos = pack(staged);
        stage(cartonNos.getFirst(), door1);
        assertRejected(() -> remove(loadId, staged, "改班次"), LoadShipmentErrorCode.SHIPMENT_HAS_STAGED_CARTONS.value());

        for (Picked picked : List.of(staged, untouched)) {
            cancelShipmentUsecase.handle(
                    new CancelShipmentCommand(IdGenerator.nextId(), picked.shipmentId(), NOW, "客戶取消"));
        }
        assertRejected(() -> stage(cartonNos.getLast(), door1), CartonStagingErrorCode.STOPPED_BY_CANCELLATION.value());
        for (Picked picked : List.of(staged, untouched)) {
            completeShipmentCancellationUsecase.execute(
                    new CompleteShipmentCancellationCommand(picked.shipmentId(), NOW));
        }

        assertThat(loads().getFirst().shipments())
                .extracting(OutboundLoadView.LoadShipment::shipmentId, OutboundLoadView.LoadShipment::progress)
                .containsExactly(tuple(staged.shipmentId(), LoadShipmentProgress.CANCELLED));
        remove(loadId, staged, "箱子已經拿走");
        assertThat(loads().getFirst().shipments()).isEmpty();
    }

    @Test
    @DisplayName("還沒排班車、還沒包完、已移除的箱子都不能集貨，各有自己的原因；別座倉庫找不到這個箱號")
    void explainsWhyACartonCannotBeStaged() {
        Picked picked = createdShipment();
        releaseAndPick(picked);
        startPackingUsecase.handle(new StartPackingCommand(picked.shipmentId(), AccessibleOwners.all(), STAFF_ID, NOW));
        PackingView packing = packTwoCartons(picked);
        String removed = packing.cartons().getFirst().cartonNo();
        String kept = packing.cartons().getLast().cartonNo();
        removeCartonsUsecase.handle(new RemoveCartonsCommand(
                picked.shipmentId(),
                AccessibleOwners.all(),
                STAFF_ID,
                List.of(packing.cartons().getFirst().cartonId()),
                "箱子破了"));

        assertRejected(() -> stage(removed, door1), CartonStagingErrorCode.CARTON_REMOVED.value());
        assertRejected(() -> stage(kept, door1), CartonStagingErrorCode.PACKING_NOT_COMPLETED.value());
        assertRejected(() -> stage("CTN-UNKNOWN", door1), CartonStagingErrorCode.CARTON_NOT_FOUND.value());
        assertRejected(
                () -> getCartonStagingUsecase.get(
                        new GetCartonStagingQuery(IdGenerator.nextId(), kept, AccessibleOwners.all())),
                CartonStagingErrorCode.CARTON_NOT_FOUND.value());

        Picked packed = createdShipment();
        releaseAndPick(packed);
        String cartonNo = pack(packed).getFirst();
        assertRejected(() -> stage(cartonNo, door1), CartonStagingErrorCode.SHIPMENT_NOT_ON_LOAD.value());
        assertThat(queue())
                .as("包好但還沒排班車的單仍然列在出貨頁，才排得進去")
                .extracting(ReleaseQueueEntry::shipmentId)
                .contains(packed.shipmentId());
    }

    @Test
    @DisplayName("停用的門口不能開班車也不能換過去；同一個班車編號重送不會再開一班")
    void refusesDisabledDoorsAndOpensOnce() {
        updateDockDoorUsecase.update(new UpdateDockDoorCommand(
                FACILITY_ID, door2, SUPERVISOR_ID, new DockDoorDetails("DOOR-2", "二號門", true), "維修"));
        assertRejected(() -> openLoad(null, door2), OutboundLoadErrorCode.DOCK_DOOR_DISABLED.value());
        UUID loadId = openLoad(null, door1);
        assertRejected(() -> change(loadId, door2, DEPARTURE, "換門"), OutboundLoadErrorCode.DOCK_DOOR_DISABLED.value());

        assertThat(openOutboundLoadUsecase.handle(openCommand(loadId, null, door1)))
                .isFalse();
        assertThat(loads()).hasSize(1);
        assertThat(records(loadId)).hasSize(1);
    }

    @Test
    @DisplayName("關閉集貨的倉庫，包好的單不用掃門口就算到門口")
    void shipmentsWithoutStagingAreReadyOncePacked() {
        updateOutboundSettingsUsecase.update(
                new UpdateOutboundSettingsCommand(FACILITY_ID, SUPERVISOR_ID, new OutboundSettings(false), "包裝台就在門口"));
        UUID loadId = openLoad(null, door1);
        Picked picked = createdShipment();
        add(loadId, picked);
        releaseAndPick(picked);
        pack(picked);

        assertThat(shipmentStatus(picked)).isEqualTo("STAGED");
        assertThat(progress(picked)).isEqualTo(LoadShipmentProgress.AT_DOOR);
    }

    private UUID dockDoor(String code) {
        return createDockDoorUsecase
                .create(new CreateDockDoorCommand(FACILITY_ID, SUPERVISOR_ID, code, code))
                .id();
    }

    private UUID openLoad(UUID carrierId, UUID dockDoorId) {
        UUID loadId = IdGenerator.nextId();
        assertThat(openOutboundLoadUsecase.handle(openCommand(loadId, carrierId, dockDoorId)))
                .isTrue();
        return loadId;
    }

    private static OpenOutboundLoadCommand openCommand(UUID loadId, UUID carrierId, UUID dockDoorId) {
        return new OpenOutboundLoadCommand(
                loadId,
                FACILITY_ID,
                carrierId == null ? DeliveryMethod.OWN_FLEET : DeliveryMethod.CARRIER,
                carrierId,
                new OutboundLoadDetails(dockDoorId, DEPARTURE),
                SUPERVISOR_ID,
                NOW);
    }

    private boolean change(UUID loadId, UUID dockDoorId, Instant plannedDepartureAt, String reason) {
        return changeOutboundLoadUsecase.handle(new ChangeOutboundLoadCommand(
                FACILITY_ID,
                loadId,
                new OutboundLoadDetails(dockDoorId, plannedDepartureAt),
                reason,
                SUPERVISOR_ID,
                NOW));
    }

    private AddShipmentsToLoadResult add(UUID loadId, Picked... shipments) {
        return addShipmentsToLoadUsecase.handle(new AddShipmentsToLoadCommand(
                FACILITY_ID,
                loadId,
                List.of(shipments).stream().map(Picked::shipmentId).toList(),
                AccessibleOwners.all(),
                SUPERVISOR_ID,
                NOW));
    }

    private void remove(UUID loadId, Picked picked, String reason) {
        removeShipmentFromLoadUsecase.handle(new RemoveShipmentFromLoadCommand(
                FACILITY_ID, loadId, picked.shipmentId(), AccessibleOwners.all(), reason, SUPERVISOR_ID, NOW));
    }

    private CartonStagingView stage(String cartonNo, UUID dockDoorId) {
        return stageCartonUsecase.handle(
                new StageCartonCommand(FACILITY_ID, cartonNo, dockDoorId, AccessibleOwners.all(), STAFF_ID, NOW));
    }

    private List<OutboundLoadView> loads() {
        return listOutboundLoadsUsecase.list(FACILITY_ID, AccessibleOwners.all());
    }

    private OutboundLoadView.LoadShipment onLoad(Picked picked) {
        return loads().stream()
                .flatMap(load -> load.shipments().stream())
                .filter(shipment -> shipment.shipmentId().equals(picked.shipmentId()))
                .findFirst()
                .orElseThrow();
    }

    private LoadShipmentProgress progress(Picked picked) {
        return onLoad(picked).progress();
    }

    private List<OutboundLoadRecordView> records(UUID loadId) {
        return listOutboundLoadRecordsUsecase.listByLoad(FACILITY_ID, loadId);
    }

    private List<CartonRecordView> cartonRecords(String cartonNo) {
        UUID cartonId = jdbcTemplate.queryForObject(
                "SELECT id FROM outbound_cartons WHERE carton_no = ?", UUID.class, cartonNo);
        return listCartonRecordsUsecase.list(cartonId, AccessibleOwners.all());
    }

    private List<ReleaseQueueEntry> queue() {
        return listReleaseQueueUsecase.list(new ListReleaseQueueQuery(FACILITY_ID, AccessibleOwners.all()));
    }

    private String shipmentStatus(Picked picked) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM outbound_shipments WHERE id = ?", String.class, picked.shipmentId());
    }

    private int count(String tableAndCondition) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + tableAndCondition, Integer.class);
    }

    private static void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, String code) {
        assertThatThrownBy(action)
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.errorCode().value()).isEqualTo(code));
    }

    private UUID carrier() {
        UUID carrierId = IdGenerator.nextId();
        jdbcTemplate.update(
                "INSERT INTO carriers (id, code, name, weight_required, shared_tracking_no_allowed, disabled)"
                        + " VALUES (?, ?, '測試物流', FALSE, TRUE, FALSE)",
                carrierId,
                "C-" + carrierId);
        return carrierId;
    }

    /** 裝成兩箱並完成包裝。 */
    private List<String> pack(Picked picked) {
        startPackingUsecase.handle(new StartPackingCommand(picked.shipmentId(), AccessibleOwners.all(), STAFF_ID, NOW));
        packTwoCartons(picked);
        return completePackingUsecase
                .handle(new CompletePackingCommand(picked.shipmentId(), AccessibleOwners.all(), STAFF_ID, NOW))
                .cartons()
                .stream()
                .map(PackingView.CartonView::cartonNo)
                .toList();
    }

    private PackingView packTwoCartons(Picked picked) {
        return packCartonsUsecase.handle(new PackCartonsCommand(
                picked.shipmentId(),
                AccessibleOwners.all(),
                STAFF_ID,
                IdGenerator.nextId(),
                2,
                List.of(new PackCartonsCommand.Line(SKU, 2)),
                null,
                null,
                NOW));
    }

    /** 一張四件的出貨單，還沒放行。 */
    private Picked createdShipment() {
        Picked picked = new Picked(
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                IdGenerator.nextId());
        createShipmentUsecase.handle(new CreateShipmentCommand(
                picked.shipmentId(),
                picked.stockOperationId(),
                picked.orderId(),
                OWNER_ID,
                FACILITY_ID,
                List.of(new MovementLine(picked.orderLineId(), picked.moveId(), SKU, 4)),
                NOW.plusSeconds(3600),
                50,
                NOW));
        return picked;
    }

    private void releaseAndPick(Picked picked) {
        UUID waveId = IdGenerator.nextId();
        releaseWaveUsecase.handle(
                new ReleaseWaveCommand(waveId, FACILITY_ID, null, null, List.of(picked.shipmentId()), NOW, STAFF_ID));
        createPickingWorkUsecase.execute(new CreatePickingWorkCommand(
                picked.stockOperationId(),
                waveId,
                List.of(new CreatePickingWorkCommand.Pick(
                        picked.orderLineId(), picked.moveId(), SKU, LOCATION_ID, 4))));
        PickingWork work =
                pickingWorkStore.findByShipmentId(picked.shipmentId()).orElseThrow();
        startPickingWorkUsecase.handle(new StartPickingWorkCommand(work.id(), STAFF_ID, NOW));
        work.pickTasks()
                .forEach(task -> confirmPickUsecase.handle(new ConfirmPickCommand(
                        task.id(),
                        STAFF_ID,
                        task.sourceLocationId(),
                        task.skuCode(),
                        task.requestedQuantity(),
                        true,
                        task.expiryDate(),
                        null,
                        NOW)));
    }

    private record Picked(UUID shipmentId, UUID orderId, UUID stockOperationId, UUID orderLineId, UUID moveId) {}
}

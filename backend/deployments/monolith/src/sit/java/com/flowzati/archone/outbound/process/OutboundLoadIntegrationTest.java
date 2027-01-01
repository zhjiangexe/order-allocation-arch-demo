package com.flowzati.archone.outbound.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.contracts.outbound.v1.ShipmentHandedOverIntegrationEvent;
import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.BusinessException;
import com.flowzati.archone.foundation.identity.IdGenerator;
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
import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadErrorCode;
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
import com.flowzati.archone.outbound.process.application.enums.LoadingErrorCode;
import com.flowzati.archone.outbound.process.application.enums.LoadingProblemType;
import com.flowzati.archone.outbound.process.application.invocation.AcceptShortDatedGoodsCommand;
import com.flowzati.archone.outbound.process.application.invocation.AddShipmentsToLoadCommand;
import com.flowzati.archone.outbound.process.application.invocation.CancelLoadCommand;
import com.flowzati.archone.outbound.process.application.invocation.CloseLoadingCommand;
import com.flowzati.archone.outbound.process.application.invocation.CompletePackingCommand;
import com.flowzati.archone.outbound.process.application.invocation.ConfirmGoodsFoundCommand;
import com.flowzati.archone.outbound.process.application.invocation.CreatePickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.GetCartonStagingQuery;
import com.flowzati.archone.outbound.process.application.invocation.HandOverLoadCommand;
import com.flowzati.archone.outbound.process.application.invocation.ListPutbackWorksQuery;
import com.flowzati.archone.outbound.process.application.invocation.LoadCartonCommand;
import com.flowzati.archone.outbound.process.application.invocation.PackCartonsCommand;
import com.flowzati.archone.outbound.process.application.invocation.RemoveCartonsCommand;
import com.flowzati.archone.outbound.process.application.invocation.RemoveShipmentFromLoadCommand;
import com.flowzati.archone.outbound.process.application.invocation.StageCartonCommand;
import com.flowzati.archone.outbound.process.application.invocation.StartPackingCommand;
import com.flowzati.archone.outbound.process.application.result.AddShipmentsToLoadResult;
import com.flowzati.archone.outbound.process.application.result.CartonStagingView;
import com.flowzati.archone.outbound.process.application.result.HandoverManifestView;
import com.flowzati.archone.outbound.process.application.result.LoadCartonResult;
import com.flowzati.archone.outbound.process.application.result.LoadDepartureResult;
import com.flowzati.archone.outbound.process.application.result.LoadingProblem;
import com.flowzati.archone.outbound.process.application.result.OutboundLoadView;
import com.flowzati.archone.outbound.process.application.result.PackingView;
import com.flowzati.archone.outbound.process.application.result.PutbackWorkView;
import com.flowzati.archone.outbound.process.application.result.ShipmentLoadingProblems;
import com.flowzati.archone.outbound.process.application.result.ShortDatedGoods;
import com.flowzati.archone.outbound.process.application.usecase.AcceptShortDatedGoodsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.AddShipmentsToLoadUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CancelLoadUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CloseLoadingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CompletePackingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ConfirmGoodsFoundUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CreatePickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.GetCartonStagingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.GetHandoverManifestUsecase;
import com.flowzati.archone.outbound.process.application.usecase.HandOverLoadUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ListCartonRecordsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ListOutboundLoadsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ListPutbackWorksUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ListShortDatedShipmentsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.LoadCartonUsecase;
import com.flowzati.archone.outbound.process.application.usecase.PackCartonsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.RemoveCartonsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.RemoveShipmentFromLoadUsecase;
import com.flowzati.archone.outbound.process.application.usecase.StageCartonUsecase;
import com.flowzati.archone.outbound.process.application.usecase.StartPackingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.SwapShortDatedPicksInteractor;
import com.flowzati.archone.outbound.putback.domain.valueobject.FoundGoods;
import com.flowzati.archone.outbound.settings.application.invocation.UpdateOutboundSettingsCommand;
import com.flowzati.archone.outbound.settings.application.usecase.UpdateOutboundSettingsUsecase;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettings;
import com.flowzati.archone.outbound.shipment.application.invocation.CancelShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.ListReleaseQueueQuery;
import com.flowzati.archone.outbound.shipment.application.invocation.MovementLine;
import com.flowzati.archone.outbound.shipment.application.result.ReleaseQueueEntry;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentLoadView;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentOrderSource;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentOrderSourceStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CancelShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.GetOrderShipmentsUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.ListReleaseQueueUsecase;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.wave.application.invocation.ReleaseWaveCommand;
import com.flowzati.archone.outbound.wave.application.usecase.ReleaseWaveUsecase;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import com.flowzati.archone.testsupport.SitDatabase;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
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

/** 班車、集貨與交運在真的資料庫上：排單、掃門口、換門口、上車、停止加箱、交接，以及同時操作與取消。 */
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
    private LoadCartonUsecase loadCartonUsecase;

    @Autowired
    private CloseLoadingUsecase closeLoadingUsecase;

    @Autowired
    private AcceptShortDatedGoodsUsecase acceptShortDatedGoodsUsecase;

    @Autowired
    private ListShortDatedShipmentsUsecase listShortDatedShipmentsUsecase;

    @Autowired
    private SwapShortDatedPicksInteractor swapShortDatedPicksInteractor;

    @Autowired
    private HandOverLoadUsecase handOverLoadUsecase;

    @Autowired
    private CancelLoadUsecase cancelLoadUsecase;

    @Autowired
    private GetHandoverManifestUsecase getHandoverManifestUsecase;

    @Autowired
    private GetOrderShipmentsUsecase getOrderShipmentsUsecase;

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
    private ListPutbackWorksUsecase listPutbackWorksUsecase;

    @Autowired
    private ConfirmGoodsFoundUsecase confirmGoodsFoundUsecase;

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
                        "台北市測試路 1 號",
                        Map.of())));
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
    @DisplayName("訂單取消後，門口還有箱子的單留在班車上提醒，拿走後才移出；沒有箱子的直接不列")
    void cancelledShipmentsStayVisibleWhileTheirCartonsAreAtTheDoor() {
        UUID loadId = openLoad(null, door1);
        Picked staged = createdShipment();
        Picked untouched = createdShipment();
        add(loadId, staged, untouched);
        releaseAndPick(staged);
        List<String> cartonNos = pack(staged);
        stage(cartonNos.getFirst(), door1);

        for (Picked picked : List.of(staged, untouched)) {
            cancelShipmentUsecase.handle(
                    new CancelShipmentCommand(IdGenerator.nextId(), picked.shipmentId(), NOW, "客戶取消"));
        }
        assertRejected(() -> stage(cartonNos.getLast(), door1), CartonStagingErrorCode.STOPPED_BY_CANCELLATION.value());
        findGoods(staged.shipmentId());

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

    @Test
    @DisplayName("逐箱上車、停止加箱、交接：每張單只交接一次，車上的箱子都在交接清單上，訂單查得到班車與簽收人")
    void handsOverAFullLoadExactlyOnce() {
        UUID loadId = openLoad(null, door1);
        Picked first = stagedShipment(loadId);
        Picked second = stagedShipment(loadId);
        String firstCarton = cartonNos(first).getFirst();
        assertThat(load(loadId, firstCarton))
                .extracting(LoadCartonResult::loaded, LoadCartonResult::cartonsLoaded, LoadCartonResult::cartonCount)
                .containsExactly(true, 1, 2);
        assertThat(load(loadId, firstCarton).cartonsLoaded()).as("再掃一次結果相同").isEqualTo(1);
        assertThat(cartonRecords(firstCarton))
                .extracting(CartonRecordView::type, CartonRecordView::userId)
                .containsExactly(
                        tuple(CartonRecordType.PACKED, STAFF_ID),
                        tuple(CartonRecordType.STAGED, STAFF_ID),
                        tuple(CartonRecordType.LOADED, STAFF_ID));
        assertRejected(() -> stage(firstCarton, door1), CartonStagingErrorCode.ALREADY_LOADED.value());
        assertRejected(() -> handOver(loadId, "王司機"), OutboundLoadErrorCode.LOADING_NOT_CLOSED.value());
        assertRejected(() -> manifest(loadId), LoadingErrorCode.MANIFEST_NOT_READY.value());

        load(loadId, cartonNos(first).getLast());
        assertThat(progress(first)).isEqualTo(LoadShipmentProgress.LOADED);
        cartonNos(second).forEach(cartonNo -> load(loadId, cartonNo));
        assertThat(close(loadId).completed()).isTrue();
        assertThat(close(loadId).completed()).as("重送").isTrue();
        assertRejected(() -> load(loadId, firstCarton), OutboundLoadErrorCode.LOADING_CLOSED.value());
        assertRejected(() -> add(loadId, createdShipment()), OutboundLoadErrorCode.LOADING_CLOSED.value());
        assertRejected(() -> change(loadId, door2, DEPARTURE, "換門"), OutboundLoadErrorCode.LOADING_CLOSED.value());

        assertThat(manifest(loadId).shipments().stream()
                        .flatMap(shipment -> shipment.cartons().stream())
                        .map(HandoverManifestView.ManifestCarton::cartonNo))
                .containsExactlyInAnyOrderElementsOf(Stream.of(first, second)
                        .flatMap(picked -> cartonNos(picked).stream())
                        .toList());
        assertThat(handedOverEvents(first)).as("確認交接前還沒通知庫存").isZero();
        assertRejected(() -> handOver(loadId, " "), OutboundLoadErrorCode.RECEIVER_REQUIRED.value());

        assertThat(handOver(loadId, "王司機").completed()).isTrue();
        assertThat(handOver(loadId, "別人").completed()).as("重送").isTrue();
        for (Picked picked : List.of(first, second)) {
            assertThat(shipmentStatus(picked)).isEqualTo("HANDED_OVER_TO_CARRIER");
            assertThat(handedOverEvents(picked)).as("只通知庫存一次").isOne();
        }
        assertThat(loads()).as("交接完不再列出").isEmpty();
        assertThat(getOrderShipmentsUsecase.query(first.orderId()).getFirst().load())
                .extracting(ShipmentLoadView::loadId, ShipmentLoadView::handedOverAt, ShipmentLoadView::receiverName)
                .containsExactly(loadId, NOW, "王司機");
        assertThat(records(loadId).subList(0, 2))
                .extracting(
                        OutboundLoadRecordView::type,
                        OutboundLoadRecordView::receiverName,
                        OutboundLoadRecordView::userId)
                .containsExactly(
                        tuple(OutboundLoadRecordType.HANDED_OVER, "王司機", SUPERVISOR_ID),
                        tuple(OutboundLoadRecordType.LOADING_CLOSED, null, SUPERVISOR_ID));
        assertRejected(() -> remove(loadId, first, "太晚了"), OutboundLoadErrorCode.FINISHED.value());
    }

    @Test
    @DisplayName("少一箱的單第一箱就上不了車，並一次列出所有原因；整張移到下一班，另一張正常交接")
    void aShipmentMissingACartonWaitsForTheNextLoad() {
        UUID loadId = openLoad(null, door1);
        UUID nextLoad = openLoad(null, door2);
        Picked complete = stagedShipment(loadId);
        Picked incomplete = createdShipment();
        add(loadId, incomplete);
        releaseAndPick(incomplete);
        String arrived = pack(incomplete).getFirst();
        stage(arrived, door1);
        jdbcTemplate.update(
                "UPDATE outbound_pick_tasks SET expiry_date = ? WHERE work_id ="
                        + " (SELECT id FROM outbound_picking_works WHERE shipment_id = ?)",
                java.sql.Date.valueOf("2000-01-01"),
                incomplete.shipmentId());

        LoadCartonResult refused = load(loadId, arrived);
        assertThat(refused.loaded()).isFalse();
        assertThat(refused.problems())
                .extracting(LoadingProblem::type)
                .containsExactly(LoadingProblemType.EXPIRED, LoadingProblemType.CARTONS_NOT_AT_DOOR);
        assertThat(count("outbound_cartons WHERE load_id IS NOT NULL")).isZero();
        assertRejected(() -> load(nextLoad, arrived), LoadingErrorCode.CARTON_NOT_ON_LOAD.value());

        cartonNos(complete).forEach(cartonNo -> load(loadId, cartonNo));
        LoadDepartureResult blocked = close(loadId);
        assertThat(blocked.completed()).isFalse();
        assertThat(blocked.shipments())
                .extracting(ShipmentLoadingProblems::shipmentId)
                .containsExactly(incomplete.shipmentId());

        remove(loadId, incomplete, "少一箱");
        assertThat(add(nextLoad, incomplete).addedShipmentIds()).containsExactly(incomplete.shipmentId());
        assertThat(close(loadId).completed()).isTrue();
        assertThat(handOver(loadId, "王司機").completed()).isTrue();
        assertThat(shipmentStatus(complete)).isEqualTo("HANDED_OVER_TO_CARRIER");
        assertThat(shipmentStatus(incomplete)).isEqualTo("PACKED");
        assertThat(onLoad(incomplete).occupiedDockDoorCodes()).containsExactly("DOOR-1");
    }

    @Test
    @DisplayName("停止加箱後才取消的單，確認交接時整班車擋下；移出後箱子回到門口並留下紀錄，其他單照常交接")
    void aShipmentCancelledAfterLoadingBlocksTheHandover() {
        UUID loadId = openLoad(null, door1);
        Picked kept = stagedShipment(loadId);
        Picked cancelled = stagedShipment(loadId);
        Stream.of(kept, cancelled).flatMap(picked -> cartonNos(picked).stream()).forEach(no -> load(loadId, no));
        close(loadId);
        cancelShipmentUsecase.handle(
                new CancelShipmentCommand(IdGenerator.nextId(), cancelled.shipmentId(), NOW, "客戶取消"));

        LoadDepartureResult blocked = handOver(loadId, "王司機");
        assertThat(blocked.completed()).isFalse();
        assertThat(blocked.shipments()).singleElement().satisfies(shipment -> {
            assertThat(shipment.shipmentId()).isEqualTo(cancelled.shipmentId());
            assertThat(shipment.problems())
                    .extracting(LoadingProblem::type)
                    .containsExactly(LoadingProblemType.CANCELLED);
        });
        assertThat(shipmentStatus(kept)).as("整班車都還沒交接").isEqualTo("STAGED");
        assertThat(handedOverEvents(kept)).isZero();

        findGoods(cancelled.shipmentId());
        assertThat(progress(cancelled)).as("箱子還在車上，要拿下來").isEqualTo(LoadShipmentProgress.CANCELLED);
        assertThat(handOver(loadId, "王司機").completed()).isFalse();
        remove(loadId, cancelled, "訂單取消，箱子已搬下車");
        assertThat(cartonRecords(cartonNos(cancelled).getFirst()).getLast())
                .extracting(CartonRecordView::type, CartonRecordView::dockDoorCode, CartonRecordView::reason)
                .containsExactly(CartonRecordType.UNLOADED, "DOOR-1", "訂單取消，箱子已搬下車");
        assertThat(manifest(loadId).shipments())
                .extracting(HandoverManifestView.ManifestShipment::shipmentId)
                .containsExactly(kept.shipmentId());
        assertThat(handOver(loadId, "王司機").completed()).isTrue();
        assertThat(handedOverEvents(cancelled)).isZero();
        assertThat(handedOverEvents(kept)).isOne();
    }

    @Test
    @DisplayName("沒有用到的班車可以取消，排好的單一起移出；車上有箱子時不能取消，空車也不能停止加箱")
    void cancelsAnUnusedLoad() {
        UUID loadId = openLoad(null, door1);
        assertRejected(() -> close(loadId), LoadingErrorCode.NOTHING_LOADED.value());
        Picked planned = stagedShipment(loadId);
        load(loadId, cartonNos(planned).getFirst());
        assertRejected(() -> cancelLoad(loadId, "車壞了"), LoadingErrorCode.CARTONS_ON_LOAD.value());

        remove(loadId, planned, "車壞了");
        add(loadId, planned);
        assertThat(cancelLoad(loadId, "車壞了")).isTrue();
        assertThat(cancelLoad(loadId, "車壞了")).as("重送").isFalse();
        assertThat(loads()).isEmpty();
        assertThat(records(loadId).subList(0, 2))
                .extracting(OutboundLoadRecordView::type, OutboundLoadRecordView::reason)
                .containsExactly(
                        tuple(OutboundLoadRecordType.CANCELLED, "車壞了"),
                        tuple(OutboundLoadRecordType.SHIPMENT_REMOVED, "車壞了"));
        assertThat(queue())
                .as("回到還沒排班車")
                .extracting(ReleaseQueueEntry::shipmentId, ReleaseQueueEntry::loadId)
                .containsExactly(tuple(planned.shipmentId(), null));
        assertRejected(() -> add(loadId, planned), OutboundLoadErrorCode.FINISHED.value());
    }

    @Test
    @DisplayName("兩個人同時掃不同箱上車、同時按確認交接，箱數不會少算，也只交接一次；重複多輪結果都一樣")
    void concurrentLoadingAndHandoverStayConsistent() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 8; round++) {
                UUID loadId = openLoad(null, door1);
                Picked picked = stagedShipment(loadId);
                List<String> cartonNos = cartonNos(picked);
                together(executor, () -> load(loadId, cartonNos.getFirst()), () -> load(loadId, cartonNos.getLast()));
                assertThat(progress(picked)).as("第 %d 輪", round + 1).isEqualTo(LoadShipmentProgress.LOADED);
                close(loadId);
                together(executor, () -> handOver(loadId, "王司機"), () -> handOver(loadId, "王司機"));
                assertThat(handedOverEvents(picked)).as("第 %d 輪", round + 1).isOne();
            }
        } finally {
            executor.shutdownNow();
        }
    }

    private static void together(ExecutorService executor, Runnable first, Runnable second) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(2);
        List<Future<Object>> running = Stream.of(first, second)
                .map(action -> executor.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    action.run();
                    return (Object) null;
                }))
                .toList();
        for (Future<Object> each : running) {
            each.get(30, TimeUnit.SECONDS);
        }
    }

    @Test
    @DisplayName("過了期限才出、貨不夠新鮮：不能上車也不能交接；貨主只同意看到的那一批，同意後照常出貨；過期的同意也不能出")
    void shortDatedGoodsWaitForTheOwner() {
        UUID loadId = openLoad(null, door1);
        Picked picked = stagedShipment(loadId);
        LocalDate expiryDate = LocalDate.parse("2026-09-10");
        setExpiry(picked, 30, expiryDate);
        String cartonNo = cartonNos(picked).getFirst();

        assertThat(load(loadId, cartonNo).problems()).singleElement().satisfies(problem -> {
            assertThat(problem.type()).isEqualTo(LoadingProblemType.SHORT_DATED);
            assertThat(problem.expiryDate()).isEqualTo(expiryDate);
            assertThat(problem.requiredExpiryDate()).isEqualTo(LocalDate.parse("2026-09-26"));
        });
        assertThat(listShortDatedShipmentsUsecase.list(OWNER_ID))
                .singleElement()
                .satisfies(shipment -> {
                    assertThat(shipment.shipmentId()).isEqualTo(picked.shipmentId());
                    assertThat(shipment.goods())
                            .containsExactly(new ShortDatedGoods(SKU, 4, expiryDate, LocalDate.parse("2026-09-26")));
                });

        assertThat(acceptShortDated(picked, expiryDate.plusDays(1)))
                .as("不是畫面上看到的那一批")
                .isFalse();
        assertThat(acceptShortDated(picked, expiryDate)).isTrue();
        assertThat(acceptShortDated(picked, expiryDate)).as("重送").isFalse();
        assertThat(listShortDatedShipmentsUsecase.list(OWNER_ID)).isEmpty();
        assertThat(jdbcTemplate.queryForList(
                        "SELECT recorded_by || ':' || reason FROM outbound_shipment_records"
                                + " WHERE shipment_id = ? AND type = 'SHORT_DATED_ACCEPTED'",
                        String.class,
                        picked.shipmentId()))
                .containsExactly(STAFF_ID + ":客戶說可以");
        assertThat(count("outbound_short_dated_acceptances WHERE quantity = 4 AND accepted_by = '" + STAFF_ID + "'"))
                .isOne();

        cartonNos(picked)
                .forEach(each -> assertThat(load(loadId, each).problems()).isEmpty());
        setExpiry(picked, 30, LocalDate.parse("2026-08-26"));
        assertThat(close(loadId).shipments())
                .flatExtracting(ShipmentLoadingProblems::problems)
                .extracting(LoadingProblem::type)
                .containsExactly(LoadingProblemType.EXPIRED);
        setExpiry(picked, 30, expiryDate);
        close(loadId);
        assertThat(handOver(loadId, "王司機").completed()).isTrue();
    }

    @Test
    @DisplayName("已放行、還沒開始揀，指定的那一批不夠新鮮：系統收回並馬上重新放行，留下原因；已經開始揀的不動")
    void swapsShortDatedGoodsBeforePickingStarts() {
        Picked waiting = createdShipment();
        UUID waveId = IdGenerator.nextId();
        releaseWaveUsecase.handle(
                new ReleaseWaveCommand(waveId, FACILITY_ID, null, null, List.of(waiting.shipmentId()), NOW, STAFF_ID));
        createPickingWorkUsecase.execute(new CreatePickingWorkCommand(
                waiting.stockOperationId(),
                waveId,
                List.of(new CreatePickingWorkCommand.Pick(
                        waiting.orderLineId(), waiting.moveId(), SKU, LOCATION_ID, 4))));
        Picked picked = createdShipment();
        releaseAndPick(picked);
        Picked fresh = createdShipment();
        setExpiry(waiting, 30, LocalDate.parse("2026-09-10"));
        setExpiry(picked, 30, LocalDate.parse("2026-09-10"));

        swapShortDatedPicksInteractor.execute();
        swapShortDatedPicksInteractor.execute();

        assertThat(shipmentStatus(waiting)).isEqualTo("RELEASED");
        assertThat(pickingWorkStore.findByShipmentId(waiting.shipmentId()))
                .as("等庫存重新選批後再建立")
                .isEmpty();
        assertThat(jdbcTemplate.queryForList(
                        "SELECT type FROM outbound_shipment_records WHERE shipment_id = ? ORDER BY id",
                        String.class,
                        waiting.shipmentId()))
                .containsExactly("CREATED", "RELEASED", "UNRELEASED", "RELEASED");
        assertThat(count("outbound_shipment_records WHERE type = 'UNRELEASED' AND recorded_by IS NULL"
                        + " AND reason = '指定的貨不夠新鮮，系統換一批'"))
                .isOne();
        assertThat(shipmentStatus(picked)).isEqualTo("PICKED");
        assertThat(shipmentStatus(fresh)).isEqualTo("CREATED");
    }

    private void setExpiry(Picked picked, int minRemainingDays, LocalDate expiryDate) {
        jdbcTemplate.update(
                "UPDATE outbound_shipment_lines SET min_remaining_days = ? WHERE move_id = ?",
                minRemainingDays,
                picked.moveId());
        jdbcTemplate.update(
                "UPDATE outbound_pick_tasks SET expiry_date = ? WHERE move_id = ?", expiryDate, picked.moveId());
    }

    private boolean acceptShortDated(Picked picked, LocalDate expiryDate) {
        return acceptShortDatedGoodsUsecase.execute(new AcceptShortDatedGoodsCommand(
                picked.shipmentId(),
                Set.of(new AcceptShortDatedGoodsCommand.Batch(SKU, expiryDate)),
                AccessibleOwners.all(),
                STAFF_ID,
                "客戶說可以",
                NOW));
    }

    /** 兩箱都到了這班車門口的出貨單。 */
    private Picked stagedShipment(UUID loadId) {
        Picked picked = createdShipment();
        add(loadId, picked);
        releaseAndPick(picked);
        pack(picked).forEach(cartonNo -> stage(cartonNo, door1));
        return picked;
    }

    private List<String> cartonNos(Picked picked) {
        return jdbcTemplate.queryForList(
                "SELECT carton_no FROM outbound_cartons WHERE shipment_id = ? ORDER BY carton_no",
                String.class,
                picked.shipmentId());
    }

    private LoadCartonResult load(UUID loadId, String cartonNo) {
        return loadCartonUsecase.handle(
                new LoadCartonCommand(FACILITY_ID, loadId, cartonNo, AccessibleOwners.all(), STAFF_ID));
    }

    private LoadDepartureResult close(UUID loadId) {
        return closeLoadingUsecase.handle(
                new CloseLoadingCommand(FACILITY_ID, loadId, AccessibleOwners.all(), SUPERVISOR_ID, NOW));
    }

    private LoadDepartureResult handOver(UUID loadId, String receiverName) {
        return handOverLoadUsecase.handle(
                new HandOverLoadCommand(FACILITY_ID, loadId, receiverName, AccessibleOwners.all(), SUPERVISOR_ID, NOW));
    }

    private boolean cancelLoad(UUID loadId, String reason) {
        return cancelLoadUsecase.handle(new CancelLoadCommand(FACILITY_ID, loadId, reason, SUPERVISOR_ID, NOW));
    }

    private HandoverManifestView manifest(UUID loadId) {
        return getHandoverManifestUsecase.get(FACILITY_ID, loadId, AccessibleOwners.all());
    }

    private int handedOverEvents(Picked picked) {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM event_outbox WHERE aggregateid = ? AND type = ?",
                Integer.class,
                picked.shipmentId().toString(),
                ShipmentHandedOverIntegrationEvent.EVENT_TYPE);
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
                        null,
                        NOW)));
    }

    private record Picked(UUID shipmentId, UUID orderId, UUID stockOperationId, UUID orderLineId, UUID moveId) {}

    private void findGoods(UUID shipmentId) {
        PutbackWorkView work =
                listPutbackWorksUsecase.list(new ListPutbackWorksQuery(FACILITY_ID, AccessibleOwners.all())).stream()
                        .filter(candidate -> candidate.shipmentId().equals(shipmentId))
                        .findFirst()
                        .orElseThrow();
        confirmGoodsFoundUsecase.handle(new ConfirmGoodsFoundCommand(
                work.putbackWorkId(),
                AccessibleOwners.all(),
                STAFF_ID,
                work.lines().stream()
                        .map(line -> new FoundGoods(line.pickTaskId(), line.pickedQuantity(), null))
                        .toList(),
                NOW));
    }
}

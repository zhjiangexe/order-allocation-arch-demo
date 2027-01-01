package com.flowzati.archone.outbound.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.BusinessAccessDeniedException;
import com.flowzati.archone.foundation.error.BusinessException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.packing.application.enums.PackingApplicationErrorCode;
import com.flowzati.archone.outbound.packing.application.result.CartonRecordView;
import com.flowzati.archone.outbound.packing.domain.enums.CartonRecordType;
import com.flowzati.archone.outbound.packing.domain.enums.PackingErrorCode;
import com.flowzati.archone.outbound.packing.domain.enums.PackingProblemType;
import com.flowzati.archone.outbound.packing.domain.valueobject.PackingProblem;
import com.flowzati.archone.outbound.picking.application.invocation.ConfirmPickCommand;
import com.flowzati.archone.outbound.picking.application.invocation.StartPickingWorkCommand;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.application.usecase.ConfirmPickUsecase;
import com.flowzati.archone.outbound.picking.application.usecase.StartPickingWorkUsecase;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.process.application.invocation.ChangeCartonShippingDetailsCommand;
import com.flowzati.archone.outbound.process.application.invocation.CompletePackingCommand;
import com.flowzati.archone.outbound.process.application.invocation.ConfirmGoodsFoundCommand;
import com.flowzati.archone.outbound.process.application.invocation.CreatePickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.GetPackingQuery;
import com.flowzati.archone.outbound.process.application.invocation.ListPutbackWorksQuery;
import com.flowzati.archone.outbound.process.application.invocation.PackCartonsCommand;
import com.flowzati.archone.outbound.process.application.invocation.RemoveCartonsCommand;
import com.flowzati.archone.outbound.process.application.invocation.StartPackingCommand;
import com.flowzati.archone.outbound.process.application.result.PackingView;
import com.flowzati.archone.outbound.process.application.result.PutbackWorkView;
import com.flowzati.archone.outbound.process.application.usecase.ChangeCartonShippingDetailsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CompletePackingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ConfirmGoodsFoundUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CreatePickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.GetPackingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ListCartonRecordsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ListPutbackWorksUsecase;
import com.flowzati.archone.outbound.process.application.usecase.PackCartonsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.RemoveCartonsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.StartPackingUsecase;
import com.flowzati.archone.outbound.putback.domain.valueobject.FoundGoods;
import com.flowzati.archone.outbound.settings.application.invocation.UpdateOutboundSettingsCommand;
import com.flowzati.archone.outbound.settings.application.usecase.UpdateOutboundSettingsUsecase;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettings;
import com.flowzati.archone.outbound.shipment.application.invocation.CancelShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.ListReleaseQueueQuery;
import com.flowzati.archone.outbound.shipment.application.invocation.MovementLine;
import com.flowzati.archone.outbound.shipment.application.result.ReleaseQueueEntry;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentOrderSource;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentView;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentOrderSourceStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CancelShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.GetOrderShipmentsUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.ListReleaseQueueUsecase;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.outbound.wave.application.invocation.ReleaseWaveCommand;
import com.flowzati.archone.outbound.wave.application.usecase.ReleaseWaveUsecase;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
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

/** 包裝在真的資料庫上：一次建很多箱、數量與物流商要求的檢查、物流單號不跨出貨單、紀錄只增不改。 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
class PackingIntegrationTest {

    private static final Instant NOW = PostgreSQLTestConfiguration.NOW;
    private static final UUID FACILITY_ID = IdGenerator.nextId();
    private static final UUID OWNER_ID = IdGenerator.nextId();
    private static final UUID STAFF_ID = IdGenerator.nextId();
    private static final UUID OTHER_STAFF_ID = IdGenerator.nextId();
    private static final UUID LOCATION_ID = IdGenerator.nextId();
    private static final String SKU = "SKU-1";

    @Autowired
    private CreateShipmentUsecase createShipmentUsecase;

    @Autowired
    private ReleaseWaveUsecase releaseWaveUsecase;

    @Autowired
    private CreatePickingWorkUsecase createPickingWorkUsecase;

    @Autowired
    private PickingWorkStore pickingWorkStore;

    @Autowired
    private StartPickingWorkUsecase startPickingWorkUsecase;

    @Autowired
    private ConfirmPickUsecase confirmPickUsecase;

    @Autowired
    private GetPackingUsecase getPackingUsecase;

    @Autowired
    private StartPackingUsecase startPackingUsecase;

    @Autowired
    private PackCartonsUsecase packCartonsUsecase;

    @Autowired
    private ChangeCartonShippingDetailsUsecase changeCartonShippingDetailsUsecase;

    @Autowired
    private RemoveCartonsUsecase removeCartonsUsecase;

    @Autowired
    private CompletePackingUsecase completePackingUsecase;

    @Autowired
    private ListCartonRecordsUsecase listCartonRecordsUsecase;

    @Autowired
    private ListReleaseQueueUsecase listReleaseQueueUsecase;

    @Autowired
    private GetOrderShipmentsUsecase getOrderShipmentsUsecase;

    @Autowired
    private CancelShipmentUsecase cancelShipmentUsecase;

    @Autowired
    private ListPutbackWorksUsecase listPutbackWorksUsecase;

    @Autowired
    private ConfirmGoodsFoundUsecase confirmGoodsFoundUsecase;

    @Autowired
    private UpdateOutboundSettingsUsecase updateOutboundSettingsUsecase;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** 這裡的出貨單沒有對應的訂單；怎麼送由每個測試指定。 */
    @MockitoBean
    private ShipmentOrderSourceStore shipmentOrderSourceStore;

    /** 下一張建立的出貨單交給哪一家物流商；{@code null} 表示用自己的車。 */
    private UUID nextCarrierId;

    @BeforeEach
    void provideOrderSources() {
        when(shipmentOrderSourceStore.findByOrderId(any()))
                .thenAnswer(call -> Optional.of(new ShipmentOrderSource(
                        "SO-" + call.getArgument(0),
                        nextCarrierId == null ? DeliveryMethod.OWN_FLEET : DeliveryMethod.CARRIER,
                        nextCarrierId,
                        "100",
                        "台北市測試路 1 號",
                        Map.of())));
    }

    @AfterEach
    void clearDatabase() {
        jdbcTemplate.update("DELETE FROM event_outbox");
        // 箱子、波次與出貨單的操作紀錄不准刪除，只能整張清空。
        jdbcTemplate.execute("TRUNCATE outbound_carton_records");
        jdbcTemplate.update("DELETE FROM outbound_cartons");
        jdbcTemplate.update("DELETE FROM outbound_packing_works");
        jdbcTemplate.execute("TRUNCATE outbound_putback_records");
        jdbcTemplate.update("DELETE FROM outbound_putback_lines");
        jdbcTemplate.update("DELETE FROM outbound_putback_works");
        jdbcTemplate.update("DELETE FROM outbound_pick_tasks");
        jdbcTemplate.update("DELETE FROM outbound_picking_works");
        jdbcTemplate.update("DELETE FROM outbound_shipment_lines");
        jdbcTemplate.execute("TRUNCATE outbound_wave_shipments, outbound_waves");
        jdbcTemplate.execute("TRUNCATE outbound_shipment_records");
        jdbcTemplate.update("DELETE FROM outbound_shipments");
        jdbcTemplate.update("DELETE FROM carriers");
        jdbcTemplate.execute("TRUNCATE outbound_facility_settings_records");
        jdbcTemplate.update("DELETE FROM outbound_facility_settings");
        jdbcTemplate.update("DELETE FROM facilities WHERE id = ?", FACILITY_ID);
    }

    @Test
    @DisplayName("12 件一箱一次建 80 箱：箱號各不相同、內容與紀錄都存進資料庫；重送不會多出箱子；完成後訂單看得到每一箱")
    void packsEightyCartonsAtOnce() {
        Picked picked = pickedShipment(null, 960);
        assertThat(queueEntry(picked).status()).isEqualTo(ShipmentStatus.PICKED);
        assertThat(packing(picked).status()).isEqualTo(PackingView.NOT_STARTED);
        assertThat(packing(picked).lines()).containsExactly(new PackingView.Line(SKU, 960, 0));

        startPackingUsecase.handle(new StartPackingCommand(picked.shipmentId(), AccessibleOwners.all(), STAFF_ID, NOW));
        PackCartonsCommand eighty = pack(picked, 80, 12, null, null);
        PackingView packed = packCartonsUsecase.handle(eighty);
        packCartonsUsecase.handle(eighty);

        assertThat(packed.cartons()).hasSize(80);
        assertThat(packed.lines()).containsExactly(new PackingView.Line(SKU, 960, 960));
        assertThat(packed.problems()).isEmpty();
        assertThat(jdbcTemplate.queryForList(
                        "SELECT carton_no FROM outbound_cartons WHERE shipment_id = ?",
                        String.class,
                        picked.shipmentId()))
                .hasSize(80)
                .doesNotHaveDuplicates()
                .allMatch(cartonNo -> cartonNo.matches("CTN\\d{10}"));
        assertThat(count("outbound_carton_lines WHERE sku_code = 'SKU-1' AND quantity = 12"))
                .isEqualTo(80);
        assertThat(count("outbound_carton_records WHERE type = 'PACKED' AND recorded_by = '" + STAFF_ID + "'"))
                .isEqualTo(80);
        ReleaseQueueEntry packing = queueEntry(picked);
        assertThat(packing.status()).isEqualTo(ShipmentStatus.PACKING);
        assertThat(packing.cartonCount()).isEqualTo(80);

        PackingView completed = completePackingUsecase.handle(
                new CompletePackingCommand(picked.shipmentId(), AccessibleOwners.all(), OTHER_STAFF_ID, NOW));

        assertThat(completed.status()).isEqualTo("COMPLETED");
        assertThat(completed.completedBy()).isEqualTo(OTHER_STAFF_ID);
        assertThat(jdbcTemplate.queryForList(
                        "SELECT type || ':' || recorded_by FROM outbound_shipment_records"
                                + " WHERE shipment_id = ? AND type IN ('PACKING_STARTED', 'PACKED') ORDER BY id",
                        String.class,
                        picked.shipmentId()))
                .containsExactly("PACKING_STARTED:" + STAFF_ID, "PACKED:" + OTHER_STAFF_ID);
        assertThat(getOrderShipmentsUsecase.query(picked.orderId()))
                .singleElement()
                .satisfies(shipment -> {
                    assertThat(shipment.status()).isEqualTo("PACKED");
                    assertThat(shipment.cartons()).hasSize(80);
                    assertThat(shipment.cartons())
                            .extracting(ShipmentView.CartonView::status)
                            .containsOnly("PACKED");
                });
        assertRejected(
                () -> packCartonsUsecase.handle(pack(picked, 1, 1, null, null)), PackingErrorCode.CLOSED.value());
    }

    @Test
    @DisplayName("裝箱數量和揀到的不同、物流商要求的重量沒填，都不能完成；補齊後可以，修改留下改之前的值")
    void cannotCompleteUntilQuantitiesMatchAndRequiredWeightsAreFilled() {
        UUID weighing = carrier(true, true);
        Picked picked = pickedShipment(weighing, 5);
        startPackingUsecase.handle(new StartPackingCommand(picked.shipmentId(), AccessibleOwners.all(), STAFF_ID, NOW));
        PackingView partly = packCartonsUsecase.handle(pack(picked, 1, 3, null, null));
        PackingView.CartonView first = partly.cartons().getFirst();

        assertThat(partly.weightRequired()).isTrue();
        assertThat(partly.problems())
                .containsExactlyInAnyOrder(
                        PackingProblem.quantityMismatch(SKU, 5, 3), PackingProblem.weightMissing(first.cartonNo()));
        assertRejected(() -> complete(picked), PackingErrorCode.HAS_PROBLEMS.value());
        assertRejected(
                () -> packCartonsUsecase.handle(pack(picked, 1, 3, null, null)),
                PackingErrorCode.QUANTITY_EXCEEDS_PICKED.value());

        PackingView packed = packCartonsUsecase.handle(pack(picked, 1, 2, null, 800));
        assertThat(packed.problems())
                .extracting(PackingProblem::type)
                .containsExactly(PackingProblemType.WEIGHT_MISSING);
        assertRejected(() -> complete(picked), PackingErrorCode.HAS_PROBLEMS.value());
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT status FROM outbound_shipments WHERE id = ?", String.class, picked.shipmentId()))
                .isEqualTo("PACKING");

        changeCartonShippingDetailsUsecase.handle(new ChangeCartonShippingDetailsCommand(
                picked.shipmentId(), first.cartonId(), AccessibleOwners.all(), OTHER_STAFF_ID, "TRACK-1", 1_250));

        assertThat(listCartonRecordsUsecase.list(first.cartonId(), AccessibleOwners.all()))
                .extracting(
                        CartonRecordView::type,
                        CartonRecordView::trackingNoBefore,
                        CartonRecordView::weightGramsBefore,
                        CartonRecordView::trackingNo,
                        CartonRecordView::weightGrams,
                        CartonRecordView::userId)
                .containsExactly(
                        tuple(CartonRecordType.PACKED, null, null, null, null, STAFF_ID),
                        tuple(CartonRecordType.SHIPPING_DETAILS_CHANGED, null, null, "TRACK-1", 1_250, OTHER_STAFF_ID));
        assertThat(complete(picked).status()).isEqualTo("COMPLETED");
        assertThatThrownBy(() -> listCartonRecordsUsecase.list(
                        first.cartonId(), AccessibleOwners.only(Set.of(IdGenerator.nextId()))))
                .isInstanceOf(BusinessAccessDeniedException.class);
    }

    @Test
    @DisplayName("同一家物流商的物流單號：同一張出貨單可以共用（物流商允許時），另一張出貨單不行；資料庫自己也擋")
    void keepsATrackingNumberWithinOneShipment() {
        UUID sharing = carrier(false, true);
        UUID perCarton = carrier(false, false);
        Picked first = startedShipment(sharing, 4);
        packCartonsUsecase.handle(pack(first, 1, 2, "SHARED-1", null));
        PackingView shared = packCartonsUsecase.handle(pack(first, 1, 2, "SHARED-1", null));
        assertThat(shared.problems()).isEmpty();

        Picked second = startedShipment(sharing, 4);
        assertRejected(
                () -> packCartonsUsecase.handle(pack(second, 1, 2, "SHARED-1", null)),
                PackingApplicationErrorCode.TRACKING_NO_USED_BY_ANOTHER_SHIPMENT.value());
        PackingView secondPacked = packCartonsUsecase.handle(pack(second, 1, 2, "OTHER-1", null));
        UUID secondCartonId = secondPacked.cartons().getFirst().cartonId();
        assertRejected(
                () -> changeCartonShippingDetailsUsecase.handle(new ChangeCartonShippingDetailsCommand(
                        second.shipmentId(), secondCartonId, AccessibleOwners.all(), STAFF_ID, "SHARED-1", null)),
                PackingApplicationErrorCode.TRACKING_NO_USED_BY_ANOTHER_SHIPMENT.value());
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "UPDATE outbound_cartons SET tracking_no = 'SHARED-1' WHERE id = ?", secondCartonId))
                .as("繞過程式直接改資料庫也改不成")
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ex_outbound_cartons_tracking_no_one_shipment");

        // 另一家物流商的單號是另一套；這一家要求每箱各自的單號。
        Picked third = startedShipment(perCarton, 4);
        packCartonsUsecase.handle(pack(third, 1, 2, "SHARED-1", null));
        assertRejected(
                () -> packCartonsUsecase.handle(pack(third, 1, 2, "SHARED-1", null)),
                PackingErrorCode.TRACKING_NO_NOT_SHAREABLE.value());

        // 把用掉單號的箱子都移除之後，別張出貨單才可以用。
        removeCartonsUsecase.handle(new RemoveCartonsCommand(
                first.shipmentId(),
                AccessibleOwners.all(),
                STAFF_ID,
                shared.cartons().stream().map(PackingView.CartonView::cartonId).toList(),
                "單號貼錯張"));
        assertThat(packCartonsUsecase
                        .handle(pack(second, 1, 2, "SHARED-1", null))
                        .problems())
                .isEmpty();

        // 自己的車沒有物流單號。
        Picked ownFleet = startedShipment(null, 4);
        assertRejected(
                () -> packCartonsUsecase.handle(pack(ownFleet, 1, 2, "ANY", null)),
                PackingErrorCode.TRACKING_NO_NOT_APPLICABLE.value());
    }

    @Test
    @DisplayName("兩張出貨單同時填同一個物流單號，只有一張成功；重複多輪結果都一樣")
    void twoShipmentsRacingForOneTrackingNumberLeaveOneWinner() throws Exception {
        UUID sharing = carrier(false, true);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 8; round++) {
                String trackingNo = "RACE-" + round;
                Picked first = startedShipment(sharing, 2);
                Picked second = startedShipment(sharing, 2);
                CyclicBarrier together = new CyclicBarrier(2);
                List<Future<PackingView>> attempts = new ArrayList<>();
                for (Picked picked : List.of(first, second)) {
                    PackCartonsCommand command = pack(picked, 1, 2, trackingNo, null);
                    attempts.add(executor.submit(() -> {
                        together.await(10, TimeUnit.SECONDS);
                        return packCartonsUsecase.handle(command);
                    }));
                }

                List<String> rejections = rejectionCodes(attempts);

                assertThat(rejections)
                        .as("第 %d 輪：後到的那一張被擋下，看到的是同一個原因", round + 1)
                        .containsExactly(PackingApplicationErrorCode.TRACKING_NO_USED_BY_ANOTHER_SHIPMENT.value());
                assertThat(jdbcTemplate.queryForObject(
                                "SELECT count(DISTINCT shipment_id) FROM outbound_cartons WHERE tracking_no = ?",
                                Integer.class,
                                trackingNo))
                        .isOne();
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("兩個人同時把同一張出貨單剩下的數量裝箱，只有一個成功，不會裝超過揀到的數量")
    void twoPackersRacingOnOneShipmentNeverPackMoreThanPicked() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 8; round++) {
                Picked picked = startedShipment(null, 6);
                CyclicBarrier together = new CyclicBarrier(2);
                List<Future<PackingView>> attempts = new ArrayList<>();
                for (int packer = 0; packer < 2; packer++) {
                    PackCartonsCommand command = pack(picked, 1, 6, null, null);
                    attempts.add(executor.submit(() -> {
                        together.await(10, TimeUnit.SECONDS);
                        return packCartonsUsecase.handle(command);
                    }));
                }

                assertThat(rejectionCodes(attempts))
                        .as("第 %d 輪", round + 1)
                        .containsExactly(PackingErrorCode.QUANTITY_EXCEEDS_PICKED.value());
                assertThat(packing(picked).lines()).containsExactly(new PackingView.Line(SKU, 6, 6));
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("移除箱子要寫原因，箱子與紀錄都留著；箱子的紀錄不能改也不能刪")
    void removedCartonsStayOnRecordAndRecordsCannotBeChanged() {
        Picked picked = startedShipment(null, 4);
        PackingView packed = packCartonsUsecase.handle(pack(picked, 2, 2, null, null));
        UUID removedId = packed.cartons().getFirst().cartonId();

        PackingView removed = removeCartonsUsecase.handle(new RemoveCartonsCommand(
                picked.shipmentId(), AccessibleOwners.all(), OTHER_STAFF_ID, List.of(removedId), "箱子破了"));

        assertThat(removed.cartons())
                .extracting(PackingView.CartonView::status, PackingView.CartonView::sequenceNo)
                .containsExactly(tuple("REMOVED", null), tuple("PACKED", 1));
        assertThat(removed.lines()).containsExactly(new PackingView.Line(SKU, 4, 2));
        assertThat(count("outbound_cartons WHERE shipment_id = '" + picked.shipmentId() + "'"))
                .isEqualTo(2);
        assertThat(listCartonRecordsUsecase.list(removedId, AccessibleOwners.all()))
                .extracting(CartonRecordView::type, CartonRecordView::userId, CartonRecordView::reason)
                .containsExactly(
                        tuple(CartonRecordType.PACKED, STAFF_ID, null),
                        tuple(CartonRecordType.REMOVED, OTHER_STAFF_ID, "箱子破了"));
        assertThat(getOrderShipmentsUsecase.query(picked.orderId()).getFirst().cartons())
                .as("訂單頁只看還在的箱子")
                .hasSize(1);
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE outbound_carton_records SET reason = '改掉'"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM outbound_carton_records"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "INSERT INTO outbound_carton_records (carton_id, type) VALUES (?, 'REMOVED')", removedId))
                .as("移除一定要有原因")
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    @DisplayName("包到一半訂單取消：不能再包，取消完成後箱子跟著取消並留下紀錄")
    void cancellationStopsPackingAndCancelsTheCartons() {
        Picked picked = startedShipment(null, 4);
        UUID cartonId = packCartonsUsecase
                .handle(pack(picked, 1, 2, null, null))
                .cartons()
                .getFirst()
                .cartonId();

        cancelShipmentUsecase.handle(new CancelShipmentCommand(IdGenerator.nextId(), picked.shipmentId(), NOW, "客戶取消"));

        assertThat(packing(picked).stoppedByCancellation()).isTrue();
        assertRejected(
                () -> packCartonsUsecase.handle(pack(picked, 1, 2, null, null)),
                "OUTBOUND_PACKING_STOPPED_BY_CANCELLATION");

        assertThat(listPutbackWorksUsecase.list(new ListPutbackWorksQuery(FACILITY_ID, AccessibleOwners.all())))
                .singleElement()
                .satisfies(work -> assertThat(work.cartons())
                        .as("還沒找到貨時，告訴人貨在哪個箱子裡")
                        .extracting(PutbackWorkView.PackedCarton::cartonNo, PutbackWorkView.PackedCarton::loaded)
                        .containsExactly(
                                tuple(packing(picked).cartons().getFirst().cartonNo(), false)));
        findGoods(picked.shipmentId());

        PackingView cancelled = packing(picked);
        assertThat(cancelled.status()).isEqualTo("CANCELLED");
        assertThat(cancelled.cartons())
                .extracting(PackingView.CartonView::status)
                .containsExactly("CANCELLED");
        assertThat(listCartonRecordsUsecase.list(cartonId, AccessibleOwners.all()))
                .extracting(CartonRecordView::type, CartonRecordView::userId)
                .containsExactly(tuple(CartonRecordType.PACKED, STAFF_ID), tuple(CartonRecordType.CANCELLED, null));
        assertThat(queueEntries()).as("取消的出貨單不在出貨頁上").isEmpty();
    }

    @Test
    @DisplayName("關閉集貨後放行的單，包裝完成就是已集貨並留下紀錄；關閉之前放行的單仍然停在已包裝")
    void stagesAtOnceWhenTheFacilityDoesNotStage() {
        jdbcTemplate.update("INSERT INTO facilities (id, code, name) VALUES (?, 'WH-PACK', '包裝測試倉')", FACILITY_ID);
        Picked releasedBefore = startedShipment(null, 12);
        updateOutboundSettingsUsecase.update(
                new UpdateOutboundSettingsCommand(FACILITY_ID, STAFF_ID, new OutboundSettings(false), "包裝台就在門口"));
        Picked releasedAfter = startedShipment(null, 12);
        for (Picked picked : List.of(releasedBefore, releasedAfter)) {
            packCartonsUsecase.handle(pack(picked, 1, 12, null, null));
            assertThat(complete(picked).status()).isEqualTo("COMPLETED");
        }

        assertThat(shipmentStatus(releasedBefore)).isEqualTo("PACKED");
        assertThat(shipmentStatus(releasedAfter)).isEqualTo("STAGED");
        assertThat(jdbcTemplate.queryForList(
                        "SELECT type FROM outbound_shipment_records WHERE shipment_id = ? ORDER BY id DESC LIMIT 2",
                        String.class,
                        releasedAfter.shipmentId()))
                .containsExactly("STAGED", "PACKED");
    }

    private String shipmentStatus(Picked picked) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM outbound_shipments WHERE id = ?", String.class, picked.shipmentId());
    }

    private static List<String> rejectionCodes(List<Future<PackingView>> attempts) throws Exception {
        List<String> codes = new ArrayList<>();
        for (Future<PackingView> attempt : attempts) {
            try {
                attempt.get(30, TimeUnit.SECONDS);
            } catch (ExecutionException exception) {
                if (!(exception.getCause() instanceof BusinessException rejected)) {
                    throw exception;
                }
                codes.add(rejected.errorCode().value());
            }
        }
        return codes;
    }

    private static void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, String code) {
        assertThatThrownBy(action)
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.errorCode().value()).isEqualTo(code));
    }

    private int count(String tableAndCondition) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + tableAndCondition, Integer.class);
    }

    private PackingView packing(Picked picked) {
        return getPackingUsecase.get(new GetPackingQuery(picked.shipmentId(), AccessibleOwners.all()));
    }

    private PackingView complete(Picked picked) {
        return completePackingUsecase.handle(
                new CompletePackingCommand(picked.shipmentId(), AccessibleOwners.all(), STAFF_ID, NOW));
    }

    private List<ReleaseQueueEntry> queueEntries() {
        return listReleaseQueueUsecase.list(new ListReleaseQueueQuery(FACILITY_ID, AccessibleOwners.all()));
    }

    private ReleaseQueueEntry queueEntry(Picked picked) {
        return queueEntries().stream()
                .filter(entry -> entry.shipmentId().equals(picked.shipmentId()))
                .findFirst()
                .orElseThrow();
    }

    /** 每次呼叫是一個新的請求；同一個指令送兩次才算重送。 */
    private PackCartonsCommand pack(Picked picked, int cartonCount, int quantity, String trackingNo, Integer weight) {
        return new PackCartonsCommand(
                picked.shipmentId(),
                AccessibleOwners.all(),
                STAFF_ID,
                IdGenerator.nextId(),
                cartonCount,
                List.of(new PackCartonsCommand.Line(SKU, quantity)),
                trackingNo,
                weight,
                NOW);
    }

    private UUID carrier(boolean weightRequired, boolean sharedTrackingNoAllowed) {
        UUID carrierId = IdGenerator.nextId();
        jdbcTemplate.update(
                "INSERT INTO carriers (id, code, name, weight_required, shared_tracking_no_allowed, disabled)"
                        + " VALUES (?, ?, ?, ?, ?, FALSE)",
                carrierId,
                "C-" + carrierId,
                "測試物流",
                weightRequired,
                sharedTrackingNoAllowed);
        return carrierId;
    }

    private Picked startedShipment(UUID carrierId, int quantity) {
        Picked picked = pickedShipment(carrierId, quantity);
        startPackingUsecase.handle(new StartPackingCommand(picked.shipmentId(), AccessibleOwners.all(), STAFF_ID, NOW));
        return picked;
    }

    /** 一張只有一個商品、已經全部揀完的出貨單。 */
    private Picked pickedShipment(UUID carrierId, int quantity) {
        Picked picked = new Picked(IdGenerator.nextId(), IdGenerator.nextId());
        UUID stockOperationId = IdGenerator.nextId();
        UUID orderLineId = IdGenerator.nextId();
        UUID moveId = IdGenerator.nextId();
        UUID waveId = IdGenerator.nextId();
        nextCarrierId = carrierId;
        createShipmentUsecase.handle(new CreateShipmentCommand(
                picked.shipmentId(),
                stockOperationId,
                picked.orderId(),
                OWNER_ID,
                FACILITY_ID,
                List.of(new MovementLine(orderLineId, moveId, SKU, quantity)),
                NOW.plusSeconds(3600),
                50,
                NOW));
        nextCarrierId = null;
        releaseWaveUsecase.handle(
                new ReleaseWaveCommand(waveId, FACILITY_ID, null, null, List.of(picked.shipmentId()), NOW, STAFF_ID));
        createPickingWorkUsecase.execute(new CreatePickingWorkCommand(
                stockOperationId,
                waveId,
                List.of(new CreatePickingWorkCommand.Pick(orderLineId, moveId, SKU, LOCATION_ID, quantity))));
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
        return picked;
    }

    private record Picked(UUID shipmentId, UUID orderId) {}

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

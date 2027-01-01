package com.flowzati.archone.outbound.process.application.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.packing.domain.valueobject.CartonLine;
import com.flowzati.archone.outbound.packing.domain.valueobject.PackingLine;
import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import com.flowzati.archone.outbound.picking.domain.enums.PickTaskStatus;
import com.flowzati.archone.outbound.process.application.enums.LoadingProblemType;
import com.flowzati.archone.outbound.process.application.policy.LoadingCheckPolicy.Subject;
import com.flowzati.archone.outbound.process.application.result.LoadingProblem;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipTo;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentLine;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LoadingCheckPolicyTest {

    private static final Instant NOW = Instant.parse("2027-03-01T02:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2027-03-01");
    private static final UUID DOOR = IdGenerator.nextId();
    private static final UUID OTHER_DOOR = IdGenerator.nextId();
    private static final UUID LOAD = IdGenerator.nextId();
    private static final String SKU = "MILK";

    @Test
    @DisplayName("五項檢查全部跑完，一次列出所有問題，不是遇到第一個就停")
    void listsEveryProblemAtOnce() {
        Shipment shipment = stagedShipment(true);
        shipment.cancel(IdGenerator.nextId(), NOW, "客戶取消", NOW);

        assertThat(types(LoadingCheckPolicy.beforeLoading(
                        subject(shipment, TODAY.minusDays(1), List.of("TRK-1"), carton(4, DOOR)))))
                .containsExactly(
                        LoadingProblemType.CANCELLED,
                        LoadingProblemType.EXPIRED,
                        LoadingProblemType.TRACKING_NO_DUPLICATED);

        assertThat(LoadingCheckPolicy.beforeLoading(subject(
                        stagedShipment(true),
                        TODAY.minusDays(1),
                        List.of("TRK-1"),
                        carton(1, DOOR),
                        carton(2, OTHER_DOOR))))
                .containsExactly(
                        LoadingProblem.quantityMismatch(SKU, 4, 3),
                        LoadingProblem.expired(SKU, TODAY.minusDays(1)),
                        LoadingProblem.trackingNoDuplicated("TRK-1"),
                        LoadingProblem.cartonsMissing(LoadingProblemType.CARTONS_NOT_AT_DOOR, 2, 1));
    }

    @Test
    @DisplayName("今天到期還沒過期；上車的箱子也算到齊；不用集貨的單不檢查門口")
    void acceptsAShipmentThatIsReady() {
        Carton loaded = carton(2, OTHER_DOOR);
        loaded.loadOnto(LOAD);
        assertThat(LoadingCheckPolicy.beforeLoading(
                        subject(stagedShipment(true), TODAY, List.of(), loaded, carton(2, DOOR))))
                .isEmpty();
        assertThat(LoadingCheckPolicy.beforeLoading(
                        subject(stagedShipment(false), null, List.of(), carton(2, null), carton(2, null))))
                .isEmpty();
    }

    @Test
    @DisplayName("停止加箱與交接時看的是車上的箱數，不是門口的")
    void departureNeedsEveryCartonOnTheLoad() {
        Carton loaded = carton(2, DOOR);
        loaded.loadOnto(LOAD);
        Carton left = carton(2, DOOR);
        Subject subject = subject(stagedShipment(true), null, List.of(), loaded, left);
        assertThat(LoadingCheckPolicy.beforeDeparture(subject))
                .containsExactly(LoadingProblem.cartonsMissing(LoadingProblemType.CARTONS_NOT_LOADED, 2, 1));

        left.loadOnto(LOAD);
        assertThat(LoadingCheckPolicy.beforeDeparture(subject)).isEmpty();
    }

    @Test
    @DisplayName("還沒包完的單只說還沒包完，不重複列出數量與箱數")
    void anUnpackedShipmentHasOneProblem() {
        assertThat(types(LoadingCheckPolicy.beforeDeparture(subject(pickedShipment(true), null, List.of()))))
                .containsExactly(LoadingProblemType.NOT_PACKED);
    }

    private static List<LoadingProblemType> types(List<LoadingProblem> problems) {
        return problems.stream().map(LoadingProblem::type).toList();
    }

    private static Subject subject(
            Shipment shipment, LocalDate expiryDate, List<String> duplicatedTrackingNos, Carton... cartons) {
        PickTask task = PickTask.rehydrate(
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                SKU,
                IdGenerator.nextId(),
                4,
                expiryDate,
                false,
                4,
                PickTaskStatus.PICKED,
                NOW,
                null,
                null,
                null);
        return new Subject(
                shipment,
                DOOR,
                List.of(cartons),
                List.of(new PackingLine(SKU, 4)),
                List.of(task),
                List.of(),
                duplicatedTrackingNos,
                TODAY);
    }

    private static Carton carton(int quantity, UUID dockDoorId) {
        UUID id = IdGenerator.nextId();
        Carton carton = Carton.pack(
                id,
                IdGenerator.nextId(),
                "CTN-" + id,
                null,
                List.of(new CartonLine(SKU, quantity)),
                null,
                null,
                IdGenerator.nextId(),
                null,
                NOW);
        if (dockDoorId != null) {
            carton.stageAt(dockDoorId);
        }
        return carton;
    }

    private static Shipment stagedShipment(boolean stagingRequired) {
        Shipment shipment = pickedShipment(stagingRequired);
        shipment.recordPackingStarted(NOW);
        shipment.recordPackingCompleted(NOW);
        shipment.stage(NOW);
        return shipment;
    }

    private static Shipment pickedShipment(boolean stagingRequired) {
        Shipment shipment = Shipment.create(
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                "SO-1",
                DeliveryMethod.OWN_FLEET,
                null,
                new ShipTo("100", "台北市測試路 1 號"),
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                List.of(new ShipmentLine(IdGenerator.nextId(), IdGenerator.nextId(), SKU, 4, null)),
                NOW.plusSeconds(3600),
                50,
                NOW);
        shipment.release(IdGenerator.nextId(), stagingRequired, NOW);
        shipment.recordPickingCompleted(NOW);
        return shipment;
    }
}

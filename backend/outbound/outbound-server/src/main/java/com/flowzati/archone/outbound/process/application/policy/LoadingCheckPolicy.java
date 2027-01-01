package com.flowzati.archone.outbound.process.application.policy;

import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.packing.domain.valueobject.PackingLine;
import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import com.flowzati.archone.outbound.process.application.enums.LoadingProblemType;
import com.flowzati.archone.outbound.process.application.result.LoadingProblem;
import com.flowzati.archone.outbound.process.application.result.ShortDatedGoods;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * 一張單能不能上車與交接。取消、數量、過期、不夠新鮮、單號重複、箱數各自檢查，全部跑完，一次列出所有問題。
 *
 * <p>三個時間點用同一組檢查，只差在箱數：上車前看箱子是不是都到了門口，停止加箱與交接時看是不是都在車上。
 */
public final class LoadingCheckPolicy {

    private static final List<Function<Subject, List<LoadingProblem>>> COMMON_CHECKS = List.of(
            LoadingCheckPolicy::cancellation,
            LoadingCheckPolicy::packing,
            LoadingCheckPolicy::quantity,
            LoadingCheckPolicy::expiry,
            LoadingCheckPolicy::shortDated,
            LoadingCheckPolicy::trackingNo);

    private LoadingCheckPolicy() {}

    /** 搬第一箱上車之前就要沒有問題。 */
    public static List<LoadingProblem> beforeLoading(Subject subject) {
        return run(subject, LoadingCheckPolicy::cartonsAtDoor);
    }

    /** 停止加箱與確認交接之前要沒有問題。 */
    public static List<LoadingProblem> beforeDeparture(Subject subject) {
        return run(subject, LoadingCheckPolicy::cartonsLoaded);
    }

    private static List<LoadingProblem> run(Subject subject, Function<Subject, List<LoadingProblem>> cartonCheck) {
        return Stream.concat(COMMON_CHECKS.stream(), Stream.of(cartonCheck))
                .flatMap(check -> check.apply(subject).stream())
                .toList();
    }

    private static List<LoadingProblem> cancellation(Subject subject) {
        return subject.shipment().isStoppedByCancellation()
                ? List.of(LoadingProblem.of(LoadingProblemType.CANCELLED))
                : List.of();
    }

    private static List<LoadingProblem> packing(Subject subject) {
        return subject.shipment().isStoppedByCancellation() || subject.isPacked()
                ? List.of()
                : List.of(LoadingProblem.of(LoadingProblemType.NOT_PACKED));
    }

    /** 還在包裝的單由 {@link #packing} 列出，這裡不重複。 */
    private static List<LoadingProblem> quantity(Subject subject) {
        if (!subject.isPacked()) {
            return List.of();
        }
        Map<String, Integer> packed = new HashMap<>();
        subject.cartons().stream()
                .flatMap(carton -> carton.lines().stream())
                .forEach(line -> packed.merge(line.skuCode(), line.quantity(), Integer::sum));
        return subject.pickedLines().stream()
                .filter(line -> packed.getOrDefault(line.skuCode(), 0) != line.quantity())
                .map(line -> LoadingProblem.quantityMismatch(
                        line.skuCode(), line.quantity(), packed.getOrDefault(line.skuCode(), 0)))
                .toList();
    }

    private static List<LoadingProblem> expiry(Subject subject) {
        return subject.pickTasks().stream()
                .filter(task -> task.pickedQuantity() > 0)
                .filter(task -> task.expiryDate() != null && task.expiryDate().isBefore(subject.today()))
                .map(task -> LoadingProblem.expired(task.skuCode(), task.expiryDate()))
                .distinct()
                .toList();
    }

    private static List<LoadingProblem> shortDated(Subject subject) {
        return subject.shortDatedGoods().stream()
                .map(LoadingProblem::shortDated)
                .toList();
    }

    private static List<LoadingProblem> trackingNo(Subject subject) {
        return subject.trackingNosUsedByOtherShipments().stream()
                .map(LoadingProblem::trackingNoDuplicated)
                .toList();
    }

    private static List<LoadingProblem> cartonsAtDoor(Subject subject) {
        if (!subject.isPacked() || !subject.shipment().stagingRequired()) {
            return List.of();
        }
        return missing(
                subject,
                LoadingProblemType.CARTONS_NOT_AT_DOOR,
                carton -> carton.isLoaded() || subject.dockDoorId().equals(carton.dockDoorId()));
    }

    private static List<LoadingProblem> cartonsLoaded(Subject subject) {
        return subject.isPacked()
                ? missing(subject, LoadingProblemType.CARTONS_NOT_LOADED, Carton::isLoaded)
                : List.of();
    }

    private static List<LoadingProblem> missing(Subject subject, LoadingProblemType type, Predicate<Carton> isInPlace) {
        int expected = subject.cartons().size();
        int actual = (int) subject.cartons().stream().filter(isInPlace).count();
        return actual == expected ? List.of() : List.of(LoadingProblem.cartonsMissing(type, expected, actual));
    }

    /**
     * 檢查需要的資料。
     *
     * @param dockDoorId 這班車現在的門口
     * @param cartons 這張單還在的箱子，不含移除的
     * @param pickedLines 包裝開始時記下的揀貨數量
     * @param shortDatedGoods 不夠新鮮、貨主還沒同意照出的貨
     * @param today 營運日期；效期早於這一天就是過期
     */
    public record Subject(
            Shipment shipment,
            UUID dockDoorId,
            List<Carton> cartons,
            List<PackingLine> pickedLines,
            List<PickTask> pickTasks,
            List<ShortDatedGoods> shortDatedGoods,
            List<String> trackingNosUsedByOtherShipments,
            LocalDate today) {

        public Subject {
            cartons = List.copyOf(cartons);
            pickedLines = List.copyOf(pickedLines);
            pickTasks = List.copyOf(pickTasks);
            shortDatedGoods = List.copyOf(shortDatedGoods);
            trackingNosUsedByOtherShipments = List.copyOf(trackingNosUsedByOtherShipments);
        }

        private boolean isPacked() {
            return shipment.status() == ShipmentStatus.PACKED || shipment.status() == ShipmentStatus.STAGED;
        }
    }
}

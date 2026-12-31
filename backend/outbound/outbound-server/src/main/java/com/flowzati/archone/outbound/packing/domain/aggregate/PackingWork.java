package com.flowzati.archone.outbound.packing.domain.aggregate;

import com.flowzati.archone.foundation.error.DomainConflictException;
import com.flowzati.archone.foundation.error.DomainRuleViolationException;
import com.flowzati.archone.outbound.packing.domain.enums.PackingErrorCode;
import com.flowzati.archone.outbound.packing.domain.enums.PackingWorkStatus;
import com.flowzati.archone.outbound.packing.domain.valueobject.CarrierRequirements;
import com.flowzati.archone.outbound.packing.domain.valueobject.CartonLine;
import com.flowzati.archone.outbound.packing.domain.valueobject.PackingLine;
import com.flowzati.archone.outbound.packing.domain.valueobject.PackingProblem;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 一張出貨單的包裝工作：要裝什麼（開始時揀到的數量），以及能不能完成。
 *
 * <p>箱子是各自獨立的 {@link Carton}；這裡只拿它們來核對，不持有。
 */
public class PackingWork {

    private final UUID id;
    private final UUID shipmentId;
    private final List<PackingLine> lines;
    private final Instant startedAt;
    private final UUID startedBy;
    private PackingWorkStatus status;
    private Instant completedAt;
    private UUID completedBy;

    private PackingWork(UUID id, UUID shipmentId, List<PackingLine> lines, UUID startedBy, Instant startedAt) {
        if (id == null || shipmentId == null || startedAt == null) {
            throw new IllegalArgumentException("Packing work requires IDs and a start time");
        }
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("Packing work requires something to pack");
        }
        Set<String> skuCodes = new HashSet<>();
        for (PackingLine line : lines) {
            if (!skuCodes.add(line.skuCode())) {
                throw new IllegalArgumentException("Packing work lists the same SKU twice: " + line.skuCode());
            }
        }
        this.id = id;
        this.shipmentId = shipmentId;
        this.lines = List.copyOf(lines);
        this.startedBy = startedBy;
        this.startedAt = startedAt;
        status = PackingWorkStatus.IN_PROGRESS;
    }

    /**
     * @param lines 每個商品揀到的數量
     * @param startedBy 開始的人；系統或沒有登入功能的部署為 {@code null}
     */
    public static PackingWork start(
            UUID id, UUID shipmentId, List<PackingLine> lines, UUID startedBy, Instant startedAt) {
        return new PackingWork(id, shipmentId, lines, startedBy, startedAt);
    }

    public static PackingWork rehydrate(
            UUID id,
            UUID shipmentId,
            List<PackingLine> lines,
            PackingWorkStatus status,
            UUID startedBy,
            Instant startedAt,
            UUID completedBy,
            Instant completedAt) {
        PackingWork work = new PackingWork(id, shipmentId, lines, startedBy, startedAt);
        if (status == null
                || (status == PackingWorkStatus.COMPLETED && completedAt == null)
                || (status == PackingWorkStatus.IN_PROGRESS && completedAt != null)) {
            throw new IllegalArgumentException("Persisted PackingWork state is invalid");
        }
        work.status = status;
        work.completedBy = completedBy;
        work.completedAt = completedAt;
        return work;
    }

    /** 建箱前檢查：每個商品都是這張單揀到的，加上已經裝的不會超過揀到的數量。 */
    public void requireRoomFor(List<CartonLine> cartonLines, int cartonCount, List<Carton> cartons) {
        requireInProgress();
        if (cartonCount <= 0) {
            throw new IllegalArgumentException("Carton count must be positive");
        }
        Map<String, Integer> packed = packedQuantities(cartons);
        for (CartonLine cartonLine : cartonLines) {
            PackingLine line = lines.stream()
                    .filter(candidate -> candidate.skuCode().equals(cartonLine.skuCode()))
                    .findFirst()
                    .orElseThrow(() -> new DomainRuleViolationException(
                            PackingErrorCode.SKU_NOT_PICKED,
                            "Shipment has no picked quantity of SKU: " + cartonLine.skuCode()));
            long total = packed.getOrDefault(line.skuCode(), 0) + (long) cartonLine.quantity() * cartonCount;
            if (total > line.quantity()) {
                throw new DomainRuleViolationException(
                        PackingErrorCode.QUANTITY_EXCEEDS_PICKED,
                        "Packing %d of SKU %s exceeds the picked quantity %d"
                                .formatted(total, line.skuCode(), line.quantity()));
            }
        }
    }

    /**
     * 填物流單號前檢查：物流商要求每一箱各自的單號時，同一個單號不能用在第二箱。
     *
     * @param newCartonCount 這個單號這次要填在幾個箱子上
     * @param otherCartons 這張出貨單其他的箱子
     */
    public void requireTrackingNoUsable(
            String trackingNo, int newCartonCount, List<Carton> otherCartons, CarrierRequirements requirements) {
        requireInProgress();
        if (requirements.sharedTrackingNoAllowed()) {
            return;
        }
        boolean alreadyUsed = otherCartons.stream()
                .filter(Carton::isPacked)
                .anyMatch(carton -> trackingNo.equals(carton.trackingNo()));
        if (newCartonCount > 1 || alreadyUsed) {
            throw new DomainRuleViolationException(
                    PackingErrorCode.TRACKING_NO_NOT_SHAREABLE,
                    "The carrier requires a tracking number of its own for every carton: " + trackingNo);
        }
    }

    /** 完成包裝前要解決的問題；每一項各自檢查，全部列出。 */
    public List<PackingProblem> problems(List<Carton> cartons, CarrierRequirements requirements) {
        List<Carton> packedCartons = cartons.stream().filter(Carton::isPacked).toList();
        List<PackingProblem> problems = new ArrayList<>();
        Map<String, Integer> packed = packedQuantities(packedCartons);
        for (PackingLine line : lines) {
            int packedQuantity = packed.getOrDefault(line.skuCode(), 0);
            if (packedQuantity != line.quantity()) {
                problems.add(PackingProblem.quantityMismatch(line.skuCode(), line.quantity(), packedQuantity));
            }
        }
        if (requirements.weightRequired()) {
            packedCartons.stream()
                    .filter(carton -> carton.weightGrams() == null)
                    .forEach(carton -> problems.add(PackingProblem.weightMissing(carton.cartonNo())));
        }
        if (!requirements.sharedTrackingNoAllowed()) {
            Map<String, Integer> uses = new LinkedHashMap<>();
            packedCartons.stream()
                    .filter(carton -> carton.trackingNo() != null)
                    .forEach(carton -> uses.merge(carton.trackingNo(), 1, Integer::sum));
            uses.forEach((trackingNo, count) -> {
                if (count > 1) {
                    problems.add(PackingProblem.trackingNoShared(trackingNo));
                }
            });
        }
        return List.copyOf(problems);
    }

    /**
     * @param completedBy 完成的人；系統或沒有登入功能的部署為 {@code null}
     * @return 是否由這次呼叫完成；已經完成時為 {@code false}
     */
    public boolean complete(
            List<Carton> cartons, CarrierRequirements requirements, UUID completedBy, Instant completedAt) {
        if (completedAt == null) {
            throw new IllegalArgumentException("Packing completion time is required");
        }
        if (status == PackingWorkStatus.COMPLETED) {
            return false;
        }
        requireInProgress();
        List<PackingProblem> problems = problems(cartons, requirements);
        if (!problems.isEmpty()) {
            throw new DomainRuleViolationException(
                    PackingErrorCode.HAS_PROBLEMS,
                    "Packing cannot be completed while %d problem(s) remain: %s".formatted(problems.size(), id));
        }
        status = PackingWorkStatus.COMPLETED;
        this.completedBy = completedBy;
        this.completedAt = completedAt;
        return true;
    }

    /** 訂單取消；保留開始與完成的時間。 */
    public boolean cancel() {
        if (status == PackingWorkStatus.CANCELLED) {
            return false;
        }
        status = PackingWorkStatus.CANCELLED;
        return true;
    }

    /** 建箱、移除箱子、改物流單號與重量只能在包裝進行中做。 */
    public void requireInProgress() {
        if (status != PackingWorkStatus.IN_PROGRESS) {
            throw new DomainConflictException(PackingErrorCode.CLOSED, "Packing work is already " + status + ": " + id);
        }
    }

    private static Map<String, Integer> packedQuantities(List<Carton> cartons) {
        Map<String, Integer> packed = new LinkedHashMap<>();
        cartons.stream()
                .filter(Carton::isPacked)
                .flatMap(carton -> carton.lines().stream())
                .forEach(line -> packed.merge(line.skuCode(), line.quantity(), Integer::sum));
        return packed;
    }

    public UUID id() {
        return id;
    }

    public UUID shipmentId() {
        return shipmentId;
    }

    /** 每個商品要裝的數量。 */
    public List<PackingLine> lines() {
        return lines;
    }

    public PackingWorkStatus status() {
        return status;
    }

    public Instant startedAt() {
        return startedAt;
    }

    /** 開始的人；系統或沒有登入功能的部署為 {@code null}。 */
    public UUID startedBy() {
        return startedBy;
    }

    public Instant completedAt() {
        return completedAt;
    }

    public UUID completedBy() {
        return completedBy;
    }
}

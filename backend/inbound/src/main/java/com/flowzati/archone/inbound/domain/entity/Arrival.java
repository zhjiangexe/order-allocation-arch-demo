package com.flowzati.archone.inbound.domain.entity;

import com.flowzati.archone.foundation.error.DomainConflictException;
import com.flowzati.archone.foundation.error.DomainRuleViolationException;
import com.flowzati.archone.foundation.error.InvalidStateTransitionException;
import com.flowzati.archone.inbound.domain.enums.ArrivalStatus;
import com.flowzati.archone.inbound.domain.enums.InboundErrorCode;
import com.flowzati.archone.inbound.domain.enums.PutawayStatus;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import com.flowzati.archone.inbound.domain.valueobject.ArrivalLine;
import com.flowzati.archone.inbound.domain.valueobject.ReasonedAction;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** 到倉紀錄：一車貨從到倉、驗收到上架。狀態由已發生的事實推算，不另外保存。 */
public class Arrival {

    private final UUID id;
    private final int sequence;
    private final ActionStamp arrived;
    private ActionStamp withdrawn;
    private ActionStamp inspected;
    private final List<ArrivalLine> lines;
    private final List<Putaway> putaways;
    private final List<AcceptedQuantityAdjustment> adjustments;
    private ReasonedAction putawayClosure;

    private Arrival(
            UUID id,
            int sequence,
            ActionStamp arrived,
            ActionStamp withdrawn,
            ActionStamp inspected,
            List<ArrivalLine> lines,
            List<Putaway> putaways,
            List<AcceptedQuantityAdjustment> adjustments,
            ReasonedAction putawayClosure) {
        if (id == null || arrived == null) {
            throw new IllegalArgumentException("Arrival requires an ID and an arrival stamp");
        }
        this.id = id;
        this.sequence = sequence;
        this.arrived = arrived;
        this.withdrawn = withdrawn;
        this.inspected = inspected;
        this.lines = new ArrayList<>(lines);
        this.putaways = new ArrayList<>(putaways);
        this.adjustments = new ArrayList<>(adjustments);
        this.putawayClosure = putawayClosure;
    }

    public static Arrival confirmed(UUID id, int sequence, ActionStamp arrived) {
        return new Arrival(id, sequence, arrived, null, null, List.of(), List.of(), List.of(), null);
    }

    /** 由 persistence adapter 還原，不重播動作。 */
    public static Arrival rehydrate(
            UUID id,
            int sequence,
            ActionStamp arrived,
            ActionStamp withdrawn,
            ActionStamp inspected,
            List<ArrivalLine> lines,
            List<Putaway> putaways,
            List<AcceptedQuantityAdjustment> adjustments,
            ReasonedAction putawayClosure) {
        return new Arrival(id, sequence, arrived, withdrawn, inspected, lines, putaways, adjustments, putawayClosure);
    }

    public ArrivalStatus status() {
        if (withdrawn != null) {
            return ArrivalStatus.WITHDRAWN;
        }
        if (inspected == null) {
            return ArrivalStatus.AWAITING_INSPECTION;
        }
        boolean everythingPutAway =
                lines.stream().allMatch(line -> putawayQuantity(line.skuCode()) == line.acceptedQuantity());
        if (putawayClosure == null && !everythingPutAway) {
            return putaways.isEmpty() ? ArrivalStatus.AWAITING_PUTAWAY : ArrivalStatus.PUTTING_AWAY;
        }
        if (putaways.isEmpty()) {
            return ArrivalStatus.CLOSED_WITHOUT_STOCK;
        }
        return putaways.stream().allMatch(putaway -> putaway.status() == PutawayStatus.STOCKED)
                ? ArrivalStatus.STOCKED
                : ArrivalStatus.STOCK_UPDATING;
    }

    /**
     * 按錯單時撤回；驗收後就有實際數量，不能再撤回。
     *
     * @return 是否為新的撤回；重送時回傳 {@code false}
     */
    public boolean withdraw(ActionStamp stamp) {
        if (withdrawn != null) {
            return false;
        }
        requireStatus("Only an arrival awaiting inspection can be withdrawn", ArrivalStatus.AWAITING_INSPECTION);
        withdrawn = stamp;
        return true;
    }

    /** @return 是否為新的驗收；同一份結果重送時回傳 {@code false} */
    public boolean completeInspection(List<ArrivalLine> inspectedLines, ActionStamp stamp) {
        requireValidInspection(inspectedLines);
        if (inspected != null && adjustments.isEmpty() && Set.copyOf(lines).equals(Set.copyOf(inspectedLines))) {
            return false;
        }
        requireStatus("Only an arrival awaiting inspection can be inspected", ArrivalStatus.AWAITING_INSPECTION);
        lines.addAll(inspectedLines);
        inspected = stamp;
        return true;
    }

    /**
     * 還沒有貨上架時重新驗收，以新的結果取代。上次有、這次沒有的商品改為 0，不刪除。
     *
     * @return 結果是否改變；與目前相同時回傳 {@code false}
     */
    public boolean reinspect(List<ArrivalLine> inspectedLines, ActionStamp stamp) {
        requireValidInspection(inspectedLines);
        if (inspected == null || withdrawn != null || !putaways.isEmpty() || putawayClosure != null) {
            throw new InvalidStateTransitionException(
                    InboundErrorCode.ARRIVAL_STATE_INVALID,
                    "Only an inspected arrival without any putaway can be inspected again, was " + status());
        }
        List<ArrivalLine> replaced = new ArrayList<>();
        for (ArrivalLine line : lines) {
            replaced.add(findLine(inspectedLines, line.skuCode()).orElse(new ArrivalLine(line.skuCode(), 0, 0)));
        }
        inspectedLines.stream()
                .filter(line -> findLine(lines, line.skuCode()).isEmpty())
                .forEach(replaced::add);
        if (replaced.equals(lines)) {
            return false;
        }
        lines.clear();
        lines.addAll(replaced);
        inspected = stamp;
        return true;
    }

    private static Optional<ArrivalLine> findLine(List<ArrivalLine> lines, String skuCode) {
        return lines.stream().filter(line -> line.skuCode().equals(skuCode)).findFirst();
    }

    private static void requireValidInspection(List<ArrivalLine> inspectedLines) {
        if (inspectedLines == null || inspectedLines.isEmpty()) {
            throw new IllegalArgumentException("Inspection requires at least one arrived SKU");
        }
        Set<String> skuCodes = new HashSet<>();
        for (ArrivalLine line : inspectedLines) {
            if (!skuCodes.add(line.skuCode())) {
                throw new IllegalArgumentException("Inspection lists the same SKU twice: " + line.skuCode());
            }
            if (line.acceptedQuantity() == 0 && line.damagedQuantity() == 0) {
                throw new IllegalArgumentException("Inspected SKU requires a quantity: " + line.skuCode());
            }
        }
    }

    /** 調整良品數量，不能低於已上架數量；數量沒有變時不留紀錄。 */
    public void adjustAcceptedQuantity(UUID adjustmentId, String skuCode, int quantity, ReasonedAction action) {
        requirePutawayOpen();
        ArrivalLine line = requireLine(skuCode);
        if (quantity < putawayQuantity(skuCode)) {
            throw new DomainRuleViolationException(
                    InboundErrorCode.ACCEPTED_BELOW_PUTAWAY,
                    "Accepted quantity of " + skuCode + " cannot be lower than the " + putawayQuantity(skuCode)
                            + " already put away");
        }
        if (quantity == line.acceptedQuantity()) {
            return;
        }
        adjustments.add(
                new AcceptedQuantityAdjustment(adjustmentId, skuCode, line.acceptedQuantity(), quantity, action));
        lines.set(lines.indexOf(line), line.withAcceptedQuantity(quantity));
    }

    /**
     * 記錄一次上架。
     *
     * @param overageReason 重新點數後確認真的多出來的原因；沒有填寫時，超過剩餘良品就拒絕
     * @return 是否為新的上架；同一筆重送時回傳 {@code false}
     */
    public boolean confirmPutaway(Putaway putaway, String overageReason, UUID adjustmentId) {
        Optional<Putaway> recorded = putaway(putaway.id());
        if (recorded.isPresent()) {
            if (!recorded.get().hasSameContent(putaway)) {
                throw new DomainConflictException(
                        InboundErrorCode.REQUEST_CONFLICT, "Putaway already has different content: " + putaway.id());
            }
            return false;
        }
        requirePutawayOpen();
        int required = Math.addExact(putawayQuantity(putaway.skuCode()), putaway.quantity());
        int accepted = requireLine(putaway.skuCode()).acceptedQuantity();
        if (required > accepted) {
            if (overageReason == null || overageReason.isBlank()) {
                throw new DomainRuleViolationException(
                        InboundErrorCode.PUTAWAY_EXCEEDS_ACCEPTED,
                        "Only " + (accepted - putawayQuantity(putaway.skuCode())) + " of " + putaway.skuCode()
                                + " remain to be put away; recount, or give a reason to accept more");
            }
            adjustAcceptedQuantity(
                    adjustmentId, putaway.skuCode(), required, new ReasonedAction(overageReason, putaway.putAway()));
        }
        putaways.add(putaway);
        return true;
    }

    /**
     * 剩餘良品無法上架時提前結束；沒有上架的數量不會增加庫存。
     *
     * @return 是否為新的結束；重送時回傳 {@code false}
     */
    public boolean closePutaway(ReasonedAction closure) {
        if (putawayClosure != null && putawayClosure.reason().equals(closure.reason())) {
            return false;
        }
        requirePutawayOpen();
        putawayClosure = closure;
        return true;
    }

    /** @return 是否剛完成；已入庫存時回傳 {@code false} */
    public boolean confirmStocked(UUID putawayId) {
        Putaway putaway = requirePutaway(putawayId);
        if (putaway.status() == PutawayStatus.STOCKED) {
            return false;
        }
        putaways.set(putaways.indexOf(putaway), putaway.stocked());
        return true;
    }

    /**
     * 等到期限仍未加進庫存時標示需要處理；已完成，或期間又重新起算的不受影響。
     *
     * @return 是否剛標示
     */
    public boolean markNeedsAttention(UUID putawayId, Instant startedAtOrBefore) {
        Putaway putaway = requirePutaway(putawayId);
        if (putaway.status() != PutawayStatus.STOCK_UPDATING
                || putaway.stockUpdateStartedAt().isAfter(startedAtOrBefore)) {
            return false;
        }
        putaways.set(putaways.indexOf(putaway), putaway.needingAttention());
        return true;
    }

    /** @return 是否重新開始；仍在更新中或已入庫存時不重複執行，回傳 {@code false} */
    public boolean retryStockUpdate(UUID putawayId, Instant at) {
        Putaway putaway = requirePutaway(putawayId);
        if (putaway.status() != PutawayStatus.NEEDS_ATTENTION) {
            return false;
        }
        putaways.set(putaways.indexOf(putaway), putaway.stockUpdateRestarted(at));
        return true;
    }

    private Putaway requirePutaway(UUID putawayId) {
        return putaway(putawayId)
                .orElseThrow(() -> new IllegalArgumentException("Putaway is not in this arrival: " + putawayId));
    }

    public Optional<Putaway> putaway(UUID putawayId) {
        return putaways.stream()
                .filter(putaway -> putaway.id().equals(putawayId))
                .findFirst();
    }

    public int putawayQuantity(String skuCode) {
        return putaways.stream()
                .filter(putaway -> putaway.skuCode().equals(skuCode))
                .mapToInt(Putaway::quantity)
                .reduce(0, Math::addExact);
    }

    private ArrivalLine requireLine(String skuCode) {
        return findLine(lines, skuCode)
                .orElseThrow(() -> new DomainRuleViolationException(
                        InboundErrorCode.SKU_NOT_ACCEPTED, "SKU was not inspected in this arrival: " + skuCode));
    }

    private void requirePutawayOpen() {
        requireStatus(
                "Arrival has no goods waiting to be put away",
                ArrivalStatus.AWAITING_PUTAWAY,
                ArrivalStatus.PUTTING_AWAY);
    }

    private void requireStatus(String message, ArrivalStatus... allowed) {
        if (!List.of(allowed).contains(status())) {
            throw new InvalidStateTransitionException(
                    InboundErrorCode.ARRIVAL_STATE_INVALID, message + ", was " + status());
        }
    }

    public UUID id() {
        return id;
    }

    public int sequence() {
        return sequence;
    }

    public ActionStamp arrived() {
        return arrived;
    }

    public ActionStamp withdrawn() {
        return withdrawn;
    }

    public ActionStamp inspected() {
        return inspected;
    }

    public List<ArrivalLine> lines() {
        return List.copyOf(lines);
    }

    public List<Putaway> putaways() {
        return List.copyOf(putaways);
    }

    public List<AcceptedQuantityAdjustment> adjustments() {
        return List.copyOf(adjustments);
    }

    public ReasonedAction putawayClosure() {
        return putawayClosure;
    }
}

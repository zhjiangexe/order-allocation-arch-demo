package com.flowzati.archone.inbound.domain.aggregate;

import com.flowzati.archone.foundation.error.DomainConflictException;
import com.flowzati.archone.foundation.error.DomainRuleViolationException;
import com.flowzati.archone.foundation.error.InvalidStateTransitionException;
import com.flowzati.archone.inbound.domain.entity.Arrival;
import com.flowzati.archone.inbound.domain.entity.Putaway;
import com.flowzati.archone.inbound.domain.enums.ArrivalStatus;
import com.flowzati.archone.inbound.domain.enums.InboundErrorCode;
import com.flowzati.archone.inbound.domain.enums.InboundOrderStatus;
import com.flowzati.archone.inbound.domain.enums.InboundRecordType;
import com.flowzati.archone.inbound.domain.enums.ReceivingClosureType;
import com.flowzati.archone.inbound.domain.enums.RecordedField;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import com.flowzati.archone.inbound.domain.valueobject.ArrivalLine;
import com.flowzati.archone.inbound.domain.valueobject.InboundOrderLine;
import com.flowzati.archone.inbound.domain.valueobject.InboundOrderRecord;
import com.flowzati.archone.inbound.domain.valueobject.ReasonedAction;
import com.flowzati.archone.inbound.domain.valueobject.ReceivingClosure;
import com.flowzati.archone.inbound.domain.valueobject.RecordedChange;
import com.flowzati.archone.inbound.domain.valueobject.SkuProgress;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 入庫單：貨主預告要送來的貨，以及每一車實際到倉後的處理。
 *
 * <p>還會不會再來一車由 {@code receivingClosure} 表示：{@code null} 代表仍在等。狀態由已發生的事實推算。
 *
 * <p>每次改變都留下一筆 {@link InboundOrderRecord}，與改變一起存檔；重送而沒有改變時不留。
 */
public class InboundOrder {

    private final UUID id;
    private final UUID ownerId;
    private final UUID facilityId;
    private final String externalOrderNo;
    private final LocalDate expectedArrivalDate;
    private final List<InboundOrderLine> lines;
    private final ActionStamp created;
    private String note;
    private ReasonedAction cancellation;
    private ReceivingClosure receivingClosure;
    private final List<Arrival> arrivals;
    private final List<InboundOrderRecord> newRecords = new ArrayList<>();

    private InboundOrder(
            UUID id,
            UUID ownerId,
            UUID facilityId,
            String externalOrderNo,
            LocalDate expectedArrivalDate,
            List<InboundOrderLine> lines,
            ActionStamp created,
            String note,
            ReasonedAction cancellation,
            ReceivingClosure receivingClosure,
            List<Arrival> arrivals) {
        if (id == null || ownerId == null || facilityId == null || created == null) {
            throw new IllegalArgumentException("Inbound order requires order, owner and facility IDs and its creation");
        }
        if (externalOrderNo == null || externalOrderNo.isBlank()) {
            throw new IllegalArgumentException("External order number is required");
        }
        if (expectedArrivalDate == null) {
            throw new IllegalArgumentException("Expected arrival date is required");
        }
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("Inbound order requires at least one line");
        }
        Set<String> skuCodes = new HashSet<>();
        for (InboundOrderLine line : lines) {
            if (!skuCodes.add(line.skuCode())) {
                throw new IllegalArgumentException("Inbound order lists the same SKU twice: " + line.skuCode());
            }
        }
        this.id = id;
        this.ownerId = ownerId;
        this.facilityId = facilityId;
        this.externalOrderNo = externalOrderNo;
        this.expectedArrivalDate = expectedArrivalDate;
        this.lines = List.copyOf(lines);
        this.created = created;
        this.note = note;
        this.cancellation = cancellation;
        this.receivingClosure = receivingClosure;
        this.arrivals = new ArrayList<>(arrivals);
    }

    public static InboundOrder create(
            UUID id,
            UUID ownerId,
            UUID facilityId,
            String externalOrderNo,
            LocalDate expectedArrivalDate,
            List<InboundOrderLine> lines,
            String note,
            ActionStamp created) {
        InboundOrder order = new InboundOrder(
                id,
                ownerId,
                facilityId,
                externalOrderNo,
                expectedArrivalDate,
                lines,
                created,
                note,
                null,
                null,
                List.of());
        order.record(InboundRecordType.ORDER_CREATED, null, null, order.noteChange(null), null, created);
        return order;
    }

    /** 由 persistence adapter 還原，不重播動作。 */
    public static InboundOrder rehydrate(
            UUID id,
            UUID ownerId,
            UUID facilityId,
            String externalOrderNo,
            LocalDate expectedArrivalDate,
            List<InboundOrderLine> lines,
            ActionStamp created,
            String note,
            ReasonedAction cancellation,
            ReceivingClosure receivingClosure,
            List<Arrival> arrivals) {
        return new InboundOrder(
                id,
                ownerId,
                facilityId,
                externalOrderNo,
                expectedArrivalDate,
                lines,
                created,
                note,
                cancellation,
                receivingClosure,
                arrivals);
    }

    public InboundOrderStatus status() {
        if (cancellation != null) {
            return InboundOrderStatus.CANCELLED;
        }
        List<ArrivalStatus> statuses =
                activeArrivals().stream().map(Arrival::status).toList();
        if (statuses.isEmpty()) {
            return InboundOrderStatus.AWAITING_ARRIVAL;
        }
        if (receivingClosure == null) {
            return hasInspectedArrival() ? InboundOrderStatus.PARTIALLY_ARRIVED : InboundOrderStatus.RECEIVING;
        }
        if (!Set.of(ArrivalStatus.STOCKED, ArrivalStatus.CLOSED_WITHOUT_STOCK).containsAll(statuses)) {
            return InboundOrderStatus.RECEIVING;
        }
        return statuses.contains(ArrivalStatus.STOCKED)
                ? InboundOrderStatus.COMPLETED
                : InboundOrderStatus.CLOSED_WITHOUT_STOCK;
    }

    /** 相同編號重送時用來判斷是不是同一份預告；備註、時間與人員不列入比較。 */
    public boolean hasSameAnnouncement(InboundOrder other) {
        return ownerId.equals(other.ownerId)
                && facilityId.equals(other.facilityId)
                && externalOrderNo.equals(other.externalOrderNo)
                && expectedArrivalDate.equals(other.expectedArrivalDate)
                && Set.copyOf(lines).equals(Set.copyOf(other.lines));
    }

    public void updateNote(String newNote, ActionStamp stamp) {
        if (Objects.equals(note, newNote)) {
            return;
        }
        String before = note;
        note = newNote;
        record(InboundRecordType.NOTE_CHANGED, null, null, noteChange(before), null, stamp);
    }

    private List<RecordedChange> noteChange(String before) {
        return Objects.equals(before, note)
                ? List.of()
                : List.of(new RecordedChange(RecordedField.NOTE, null, before, note));
    }

    /** 貨還沒到倉才能取消。 */
    public void cancel(ReasonedAction action) {
        if (cancellation != null && cancellation.reason().equals(action.reason())) {
            return;
        }
        if (status() != InboundOrderStatus.AWAITING_ARRIVAL) {
            throw new InvalidStateTransitionException(
                    InboundErrorCode.ORDER_NOT_CANCELLABLE,
                    "Only an inbound order awaiting arrival can be cancelled, was " + status());
        }
        cancellation = action;
        record(InboundRecordType.ORDER_CANCELLED, null, null, List.of(), action.reason(), action.stamp());
    }

    /** 記錄一車到倉；已結束的入庫單不再接受新的一車，要另外開單。 */
    public void confirmArrival(UUID arrivalId, ActionStamp stamp) {
        if (arrivals.stream().anyMatch(arrival -> arrival.id().equals(arrivalId))) {
            return;
        }
        if (cancellation != null || receivingClosure != null) {
            throw new InvalidStateTransitionException(
                    InboundErrorCode.RECEIVING_CLOSED,
                    "Inbound order no longer accepts arrivals; create another order, was " + status());
        }
        arrivals.add(Arrival.confirmed(arrivalId, arrivals.size() + 1, stamp));
        record(InboundRecordType.ARRIVAL_CONFIRMED, arrivalId, null, List.of(), null, stamp);
    }

    public void withdrawArrival(UUID arrivalId, ActionStamp stamp) {
        if (requireArrival(arrivalId).withdraw(stamp)) {
            record(InboundRecordType.ARRIVAL_WITHDRAWN, arrivalId, null, List.of(), null, stamp);
        }
    }

    /**
     * 完成一車的驗收。
     *
     * @param moreExpected 良品還沒到齊時必填：{@code true} 還會再送，{@code false} 就這些了
     */
    public void completeInspection(
            UUID arrivalId, List<ArrivalLine> inspectedLines, Boolean moreExpected, ActionStamp stamp) {
        requireSkusInOrder(inspectedLines);
        Arrival arrival = requireArrival(arrivalId);
        if (arrival.completeInspection(inspectedLines, stamp)) {
            record(
                    InboundRecordType.INSPECTED,
                    arrivalId,
                    null,
                    quantityChanges(List.of(), arrival.lines()),
                    null,
                    stamp);
            decideWhetherMoreIsExpected(true, moreExpected, stamp);
        }
    }

    /**
     * 還沒有貨上架前重新驗收一車，以新的結果取代。
     *
     * @param moreExpected 良品還沒到齊時必填，意思與驗收時相同；人員已決定不再等下一車時不必填
     */
    public void reinspect(
            UUID arrivalId, List<ArrivalLine> inspectedLines, Boolean moreExpected, ReasonedAction action) {
        requireSkusInOrder(inspectedLines);
        Arrival arrival = requireArrival(arrivalId);
        List<ArrivalLine> before = arrival.lines();
        if (arrival.reinspect(inspectedLines, action.stamp())) {
            record(
                    InboundRecordType.REINSPECTED,
                    arrivalId,
                    null,
                    quantityChanges(before, arrival.lines()),
                    action.reason(),
                    action.stamp());
            decideWhetherMoreIsExpected(true, moreExpected, action.stamp());
        }
    }

    private void requireSkusInOrder(List<ArrivalLine> inspectedLines) {
        for (ArrivalLine line : inspectedLines) {
            if (lines.stream().noneMatch(ordered -> ordered.skuCode().equals(line.skuCode()))) {
                throw new DomainRuleViolationException(
                        InboundErrorCode.SKU_NOT_IN_ORDER,
                        "SKU is not in this inbound order; create another order for it: " + line.skuCode());
            }
        }
    }

    /**
     * 調整一車的良品數量。
     *
     * @param moreExpected 原本因到齊而自動結束、調低後又不足時必填，意思與驗收時相同
     */
    public void adjustAcceptedQuantity(
            UUID arrivalId,
            UUID adjustmentId,
            String skuCode,
            int quantity,
            Boolean moreExpected,
            ReasonedAction action) {
        Arrival arrival = requireArrival(arrivalId);
        List<ArrivalLine> before = arrival.lines();
        arrival.adjustAcceptedQuantity(adjustmentId, skuCode, quantity, action);
        recordAdjustment(arrival, before, action.reason(), action.stamp());
        decideWhetherMoreIsExpected(false, moreExpected, action.stamp());
    }

    public void confirmPutaway(UUID arrivalId, Putaway putaway, String overageReason, UUID adjustmentId) {
        boolean usedByAnotherArrival = arrivals.stream()
                .anyMatch(arrival -> !arrival.id().equals(arrivalId)
                        && arrival.putaway(putaway.id()).isPresent());
        if (usedByAnotherArrival) {
            throw new DomainConflictException(
                    InboundErrorCode.REQUEST_CONFLICT, "Putaway belongs to another arrival: " + putaway.id());
        }
        Arrival arrival = requireArrival(arrivalId);
        List<ArrivalLine> before = arrival.lines();
        if (!arrival.confirmPutaway(putaway, overageReason, adjustmentId)) {
            return;
        }
        recordAdjustment(arrival, before, overageReason, putaway.putAway());
        record(InboundRecordType.PUTAWAY_CONFIRMED, arrivalId, putaway.id(), List.of(), null, putaway.putAway());
        decideWhetherMoreIsExpected(false, null, putaway.putAway());
    }

    public void closePutaway(UUID arrivalId, ReasonedAction closure) {
        if (requireArrival(arrivalId).closePutaway(closure)) {
            record(InboundRecordType.PUTAWAY_CLOSED, arrivalId, null, List.of(), closure.reason(), closure.stamp());
        }
    }

    /** 選了「還會再送」但後來沒有再來時結案。 */
    public void closeReceiving(ReasonedAction action) {
        if (receivingClosure != null
                && receivingClosure.type() == ReceivingClosureType.CLOSED_WITH_REASON
                && receivingClosure.reason().equals(action.reason())) {
            return;
        }
        if (status() != InboundOrderStatus.PARTIALLY_ARRIVED) {
            throw new InvalidStateTransitionException(
                    InboundErrorCode.RECEIVING_NOT_CLOSABLE,
                    "Only an inbound order waiting for more arrivals can be closed, was " + status());
        }
        changeReceivingClosure(
                new ReceivingClosure(ReceivingClosureType.CLOSED_WITH_REASON, action.reason(), action.stamp()),
                action.stamp());
    }

    public void confirmStocked(UUID putawayId, ActionStamp stamp) {
        Arrival arrival = requireArrivalOfPutaway(putawayId);
        if (arrival.confirmStocked(putawayId)) {
            record(InboundRecordType.STOCK_UPDATED, arrival.id(), putawayId, List.of(), null, stamp);
        }
    }

    /** 等到期限仍未加進庫存時標示需要處理；已完成，或期間又重新起算的不受影響。 */
    public void markNeedsAttention(UUID putawayId, Instant startedAtOrBefore, ActionStamp stamp) {
        Arrival arrival = requireArrivalOfPutaway(putawayId);
        if (arrival.markNeedsAttention(putawayId, startedAtOrBefore)) {
            record(InboundRecordType.STOCK_UPDATE_OVERDUE, arrival.id(), putawayId, List.of(), null, stamp);
        }
    }

    /** @return 是否重新開始；仍在更新中或已入庫存時不重複執行，回傳 {@code false} */
    public boolean retryStockUpdate(UUID putawayId, ActionStamp stamp) {
        Arrival arrival = requireArrivalOfPutaway(putawayId);
        if (!arrival.retryStockUpdate(putawayId, stamp.at())) {
            return false;
        }
        record(InboundRecordType.STOCK_UPDATE_RETRIED, arrival.id(), putawayId, List.of(), null, stamp);
        return true;
    }

    /** 過了預定到倉日還沒有車到倉；逾期仍可到倉。 */
    public boolean isOverdue(LocalDate today) {
        return status() == InboundOrderStatus.AWAITING_ARRIVAL && expectedArrivalDate.isBefore(today);
    }

    /**
     * 良品到齊就自動結束；不足時由人員決定還會不會再送。
     *
     * <p>人員已決定結束的單維持結束。先前自動結束、後來調低數量而又不足時，自動結束的理由已不成立，必須重新決定。
     */
    private void decideWhetherMoreIsExpected(boolean afterInspection, Boolean moreExpected, ActionStamp stamp) {
        boolean closedAutomatically =
                receivingClosure != null && receivingClosure.type() == ReceivingClosureType.ALL_RECEIVED;
        if (progress().stream().allMatch(sku -> sku.outstandingQuantity() == 0)) {
            if (receivingClosure == null) {
                changeReceivingClosure(new ReceivingClosure(ReceivingClosureType.ALL_RECEIVED, null, stamp), stamp);
            }
            return;
        }
        boolean decisionNeeded = closedAutomatically || (receivingClosure == null && afterInspection);
        if (!decisionNeeded) {
            return;
        }
        if (moreExpected == null) {
            throw new DomainRuleViolationException(
                    InboundErrorCode.REMAINING_DECISION_REQUIRED,
                    "Accepted quantity is short; decide whether more will arrive");
        }
        changeReceivingClosure(
                moreExpected ? null : new ReceivingClosure(ReceivingClosureType.CONFIRMED_NO_MORE, null, stamp), stamp);
    }

    private void changeReceivingClosure(ReceivingClosure closure, ActionStamp stamp) {
        if (receivingClosure == null && closure == null) {
            return;
        }
        String before = closureName(receivingClosure);
        receivingClosure = closure;
        record(
                closure == null ? InboundRecordType.RECEIVING_REOPENED : InboundRecordType.RECEIVING_CLOSED,
                null,
                null,
                List.of(new RecordedChange(RecordedField.RECEIVING_CLOSURE, null, before, closureName(closure))),
                closure == null ? null : closure.reason(),
                stamp);
    }

    private static String closureName(ReceivingClosure closure) {
        return closure == null ? null : closure.type().name();
    }

    /** 上架超過剩餘良品時也會一併調高良品，因此兩個動作共用；數量沒有變就不留紀錄。 */
    private void recordAdjustment(Arrival arrival, List<ArrivalLine> before, String reason, ActionStamp stamp) {
        List<RecordedChange> changes = quantityChanges(before, arrival.lines());
        if (!changes.isEmpty()) {
            record(InboundRecordType.ACCEPTED_QUANTITY_ADJUSTED, arrival.id(), null, changes, reason, stamp);
        }
    }

    private static List<RecordedChange> quantityChanges(List<ArrivalLine> before, List<ArrivalLine> after) {
        List<RecordedChange> changes = new ArrayList<>();
        for (ArrivalLine line : after) {
            Optional<ArrivalLine> old = before.stream()
                    .filter(candidate -> candidate.skuCode().equals(line.skuCode()))
                    .findFirst();
            addQuantityChange(
                    changes,
                    RecordedField.ACCEPTED_QUANTITY,
                    line.skuCode(),
                    old.map(ArrivalLine::acceptedQuantity),
                    line.acceptedQuantity());
            addQuantityChange(
                    changes,
                    RecordedField.DAMAGED_QUANTITY,
                    line.skuCode(),
                    old.map(ArrivalLine::damagedQuantity),
                    line.damagedQuantity());
        }
        return changes;
    }

    private static void addQuantityChange(
            List<RecordedChange> changes, RecordedField field, String skuCode, Optional<Integer> before, int after) {
        if (before.isEmpty() || before.get() != after) {
            changes.add(new RecordedChange(
                    field, skuCode, before.map(String::valueOf).orElse(null), String.valueOf(after)));
        }
    }

    private void record(
            InboundRecordType type,
            UUID arrivalId,
            UUID putawayId,
            List<RecordedChange> changes,
            String reason,
            ActionStamp stamp) {
        newRecords.add(new InboundOrderRecord(type, arrivalId, putawayId, changes, reason, stamp));
    }

    /** 取出尚未存檔的紀錄；取出後清空，同一筆不會存兩次。 */
    public List<InboundOrderRecord> takeNewRecords() {
        List<InboundOrderRecord> records = List.copyOf(newRecords);
        newRecords.clear();
        return records;
    }

    /** 依預告的商品順序列出每個商品的進度。 */
    public List<SkuProgress> progress() {
        return lines.stream()
                .map(line -> new SkuProgress(
                        line.skuCode(),
                        line.expectedQuantity(),
                        inspectedLines(line.skuCode()).stream()
                                .mapToInt(ArrivalLine::acceptedQuantity)
                                .reduce(0, Math::addExact),
                        inspectedLines(line.skuCode()).stream()
                                .mapToInt(ArrivalLine::damagedQuantity)
                                .reduce(0, Math::addExact),
                        arrivals.stream()
                                .mapToInt(arrival -> arrival.putawayQuantity(line.skuCode()))
                                .reduce(0, Math::addExact)))
                .toList();
    }

    private List<ArrivalLine> inspectedLines(String skuCode) {
        return arrivals.stream()
                .flatMap(arrival -> arrival.lines().stream())
                .filter(line -> line.skuCode().equals(skuCode))
                .toList();
    }

    public Optional<Arrival> arrival(UUID arrivalId) {
        return arrivals.stream()
                .filter(arrival -> arrival.id().equals(arrivalId))
                .findFirst();
    }

    public Optional<Putaway> putaway(UUID putawayId) {
        return arrivals.stream()
                .flatMap(arrival -> arrival.putaway(putawayId).stream())
                .findFirst();
    }

    private Arrival requireArrivalOfPutaway(UUID putawayId) {
        return arrivals.stream()
                .filter(arrival -> arrival.putaway(putawayId).isPresent())
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Putaway is not in this order: " + putawayId));
    }

    private Arrival requireArrival(UUID arrivalId) {
        return arrival(arrivalId)
                .orElseThrow(() -> new IllegalArgumentException("Arrival is not in this order: " + arrivalId));
    }

    private List<Arrival> activeArrivals() {
        return arrivals.stream().filter(arrival -> arrival.withdrawn() == null).toList();
    }

    private boolean hasInspectedArrival() {
        return arrivals.stream().anyMatch(arrival -> arrival.inspected() != null);
    }

    public UUID id() {
        return id;
    }

    public UUID ownerId() {
        return ownerId;
    }

    public UUID facilityId() {
        return facilityId;
    }

    public String externalOrderNo() {
        return externalOrderNo;
    }

    public LocalDate expectedArrivalDate() {
        return expectedArrivalDate;
    }

    public List<InboundOrderLine> lines() {
        return lines;
    }

    public ActionStamp created() {
        return created;
    }

    public String note() {
        return note;
    }

    public ReasonedAction cancellation() {
        return cancellation;
    }

    public ReceivingClosure receivingClosure() {
        return receivingClosure;
    }

    public List<Arrival> arrivals() {
        return List.copyOf(arrivals);
    }
}

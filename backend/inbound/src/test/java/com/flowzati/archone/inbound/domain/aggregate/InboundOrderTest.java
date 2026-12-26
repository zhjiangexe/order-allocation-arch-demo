package com.flowzati.archone.inbound.domain.aggregate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.foundation.error.BusinessException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inbound.domain.entity.Arrival;
import com.flowzati.archone.inbound.domain.entity.Putaway;
import com.flowzati.archone.inbound.domain.enums.ArrivalStatus;
import com.flowzati.archone.inbound.domain.enums.InboundErrorCode;
import com.flowzati.archone.inbound.domain.enums.InboundOrderStatus;
import com.flowzati.archone.inbound.domain.enums.InboundRecordType;
import com.flowzati.archone.inbound.domain.enums.PutawayStatus;
import com.flowzati.archone.inbound.domain.enums.ReceivingClosureType;
import com.flowzati.archone.inbound.domain.enums.RecordedField;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import com.flowzati.archone.inbound.domain.valueobject.ArrivalLine;
import com.flowzati.archone.inbound.domain.valueobject.InboundOrderLine;
import com.flowzati.archone.inbound.domain.valueobject.InboundOrderRecord;
import com.flowzati.archone.inbound.domain.valueobject.ReasonedAction;
import com.flowzati.archone.inbound.domain.valueobject.RecordedChange;
import com.flowzati.archone.inbound.domain.valueobject.SkuProgress;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("入庫單")
class InboundOrderTest {

    private static final UUID USER = IdGenerator.nextId();
    private static final UUID LOCATION = IdGenerator.nextId();
    private static final ActionStamp STAMP = new ActionStamp(Instant.parse("2026-12-26T02:00:00Z"), USER);
    private static final ActionStamp SYSTEM = new ActionStamp(Instant.parse("2026-12-26T03:00:00Z"), null);
    private static final UUID TRUCK_1 = IdGenerator.nextId();
    private static final UUID TRUCK_2 = IdGenerator.nextId();

    @Test
    @DisplayName("一車到齊、分批上架，全部加進庫存後才是已入庫")
    void completesOnlyAfterEveryPutawayIsStocked() {
        InboundOrder order = order(line("A", 100));
        assertThat(order.status()).isEqualTo(InboundOrderStatus.AWAITING_ARRIVAL);

        order.confirmArrival(TRUCK_1, STAMP);
        assertThat(order.status()).isEqualTo(InboundOrderStatus.RECEIVING);
        assertThat(truck(order, TRUCK_1).status()).isEqualTo(ArrivalStatus.AWAITING_INSPECTION);

        order.completeInspection(TRUCK_1, List.of(inspected("A", 98, 2)), false, STAMP);
        assertThat(truck(order, TRUCK_1).status()).isEqualTo(ArrivalStatus.AWAITING_PUTAWAY);

        Putaway first = putaway("A", 60);
        Putaway second = putaway("A", 38);
        order.confirmPutaway(TRUCK_1, first, null, IdGenerator.nextId());
        assertThat(truck(order, TRUCK_1).status()).isEqualTo(ArrivalStatus.PUTTING_AWAY);
        order.confirmPutaway(TRUCK_1, second, null, IdGenerator.nextId());
        assertThat(truck(order, TRUCK_1).status()).isEqualTo(ArrivalStatus.STOCK_UPDATING);

        order.confirmStocked(first.id(), STAMP);
        assertThat(order.status()).isEqualTo(InboundOrderStatus.RECEIVING);
        order.confirmStocked(second.id(), STAMP);
        assertThat(truck(order, TRUCK_1).status()).isEqualTo(ArrivalStatus.STOCKED);
        assertThat(order.status()).isEqualTo(InboundOrderStatus.COMPLETED);
    }

    @Test
    @DisplayName("第一車還在上架，第二車就能到倉；良品到齊後自動不再等下一車")
    void handlesTrucksIndependently() {
        InboundOrder order = order(line("A", 100));
        order.confirmArrival(TRUCK_1, STAMP);
        order.completeInspection(TRUCK_1, List.of(inspected("A", 60, 0)), true, STAMP);
        assertThat(order.status()).isEqualTo(InboundOrderStatus.PARTIALLY_ARRIVED);

        order.confirmPutaway(TRUCK_1, putaway("A", 20), null, IdGenerator.nextId());
        order.confirmArrival(TRUCK_2, STAMP);
        order.completeInspection(TRUCK_2, List.of(inspected("A", 40, 0)), null, STAMP);

        assertThat(truck(order, TRUCK_1).status()).isEqualTo(ArrivalStatus.PUTTING_AWAY);
        assertThat(truck(order, TRUCK_2).sequence()).isEqualTo(2);
        assertThat(order.receivingClosure().type()).isEqualTo(ReceivingClosureType.ALL_RECEIVED);
        assertThat(order.status()).isEqualTo(InboundOrderStatus.RECEIVING);
    }

    @Test
    @DisplayName("尚欠只看良品，每個商品分開計算，不互相抵銷")
    void calculatesOutstandingPerSkuFromAcceptedQuantity() {
        InboundOrder order = order(line("A", 100), line("B", 50));
        order.confirmArrival(TRUCK_1, STAMP);
        order.completeInspection(TRUCK_1, List.of(inspected("A", 110, 0), inspected("B", 20, 30)), true, STAMP);

        assertThat(order.progress())
                .extracting(SkuProgress::outstandingQuantity, SkuProgress::excessQuantity)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(0, 10), org.assertj.core.groups.Tuple.tuple(30, 0));
    }

    @Test
    @DisplayName("良品不足時必須決定還會不會再送；選就這些了便不再收新的一車")
    void requiresADecisionWhenShort() {
        InboundOrder order = order(line("A", 100), line("B", 50));
        order.confirmArrival(TRUCK_1, STAMP);

        assertRejected(
                () -> order.completeInspection(TRUCK_1, List.of(inspected("A", 100, 0)), null, STAMP),
                InboundErrorCode.REMAINING_DECISION_REQUIRED);

        InboundOrder ended = order(line("A", 100), line("B", 50));
        ended.confirmArrival(TRUCK_1, STAMP);
        ended.completeInspection(TRUCK_1, List.of(inspected("A", 100, 0)), false, STAMP);
        assertThat(ended.receivingClosure().type()).isEqualTo(ReceivingClosureType.CONFIRMED_NO_MORE);
        assertRejected(() -> ended.confirmArrival(TRUCK_2, STAMP), InboundErrorCode.RECEIVING_CLOSED);
    }

    @Test
    @DisplayName("後來沒有再送時填原因結案；不是在等下一車就不能結案")
    void closesReceivingWithAReason() {
        InboundOrder order = order(line("A", 100));
        assertRejected(() -> order.closeReceiving(reason("不送了")), InboundErrorCode.RECEIVING_NOT_CLOSABLE);
        order.confirmArrival(TRUCK_1, STAMP);
        assertRejected(() -> order.closeReceiving(reason("不送了")), InboundErrorCode.RECEIVING_NOT_CLOSABLE);
        order.completeInspection(TRUCK_1, List.of(inspected("A", 60, 0)), true, STAMP);

        assertThatIllegalArgumentException().isThrownBy(() -> order.closeReceiving(reason(" ")));
        order.closeReceiving(reason("貨主通知不送了"));

        assertThat(order.receivingClosure().type()).isEqualTo(ReceivingClosureType.CLOSED_WITH_REASON);
        assertThat(order.status()).isEqualTo(InboundOrderStatus.RECEIVING);
    }

    @Test
    @DisplayName("結案時已到倉的車仍可完成驗收，不再詢問還會不會再送")
    void finishesTrucksAlreadyHereAfterClosing() {
        InboundOrder order = order(line("A", 100));
        order.confirmArrival(TRUCK_1, STAMP);
        order.completeInspection(TRUCK_1, List.of(inspected("A", 60, 0)), true, STAMP);
        order.confirmArrival(TRUCK_2, STAMP);
        order.closeReceiving(reason("後面不送了"));

        order.completeInspection(TRUCK_2, List.of(inspected("A", 10, 0)), null, STAMP);

        assertThat(truck(order, TRUCK_2).status()).isEqualTo(ArrivalStatus.AWAITING_PUTAWAY);
        assertThat(order.receivingClosure().type()).isEqualTo(ReceivingClosureType.CLOSED_WITH_REASON);
    }

    @Test
    @DisplayName("某一車全部不良時只有那一車結束，入庫單繼續等")
    void endsOnlyTheTruckWhenEverythingIsDamaged() {
        InboundOrder order = order(line("A", 100));
        order.confirmArrival(TRUCK_1, STAMP);
        order.completeInspection(TRUCK_1, List.of(inspected("A", 0, 100)), true, STAMP);

        assertThat(truck(order, TRUCK_1).status()).isEqualTo(ArrivalStatus.CLOSED_WITHOUT_STOCK);
        assertThat(order.status()).isEqualTo(InboundOrderStatus.PARTIALLY_ARRIVED);

        order.closeReceiving(reason("不補送"));
        assertThat(order.status()).isEqualTo(InboundOrderStatus.CLOSED_WITHOUT_STOCK);
    }

    @Test
    @DisplayName("按錯單可在驗收前撤回，入庫單回到原本狀態並留下紀錄；驗收後不能撤回")
    void withdrawsBeforeInspectionOnly() {
        InboundOrder order = order(line("A", 100));
        order.confirmArrival(TRUCK_1, STAMP);
        order.withdrawArrival(TRUCK_1, STAMP);

        assertThat(order.status()).isEqualTo(InboundOrderStatus.AWAITING_ARRIVAL);
        assertThat(truck(order, TRUCK_1).withdrawn()).isEqualTo(STAMP);
        assertRejected(
                () -> order.completeInspection(TRUCK_1, List.of(inspected("A", 100, 0)), null, STAMP),
                InboundErrorCode.ARRIVAL_STATE_INVALID);

        order.confirmArrival(TRUCK_2, STAMP);
        order.completeInspection(TRUCK_2, List.of(inspected("A", 100, 0)), null, STAMP);
        assertRejected(() -> order.withdrawArrival(TRUCK_2, STAMP), InboundErrorCode.ARRIVAL_STATE_INVALID);
    }

    @Test
    @DisplayName("到倉前可以取消，到倉後不行；取消後不能到倉")
    void cancelsBeforeArrivalOnly() {
        InboundOrder order = order(line("A", 100));
        order.cancel(reason("貨主改期"));
        assertThat(order.status()).isEqualTo(InboundOrderStatus.CANCELLED);
        assertRejected(() -> order.confirmArrival(TRUCK_1, STAMP), InboundErrorCode.RECEIVING_CLOSED);

        InboundOrder arrived = order(line("A", 100));
        arrived.confirmArrival(TRUCK_1, STAMP);
        assertRejected(() -> arrived.cancel(reason("貨主改期")), InboundErrorCode.ORDER_NOT_CANCELLABLE);
    }

    @Test
    @DisplayName("上架超過剩餘良品會被擋下；填原因後同時調高良品並留下前後數量")
    void raisesAcceptedQuantityOnlyWithAReason() {
        InboundOrder order = inspectedOrder(98);
        order.confirmPutaway(TRUCK_1, putaway("A", 60), null, IdGenerator.nextId());

        assertRejected(
                () -> order.confirmPutaway(TRUCK_1, putaway("A", 40), null, IdGenerator.nextId()),
                InboundErrorCode.PUTAWAY_EXCEEDS_ACCEPTED);
        assertThat(truck(order, TRUCK_1).putawayQuantity("A")).isEqualTo(60);

        order.confirmPutaway(TRUCK_1, putaway("A", 40), "重新點數為 100", IdGenerator.nextId());

        assertThat(truck(order, TRUCK_1).lines()).containsExactly(inspected("A", 100, 0));
        assertThat(truck(order, TRUCK_1).adjustments()).singleElement().satisfies(adjustment -> {
            assertThat(adjustment.quantityBefore()).isEqualTo(98);
            assertThat(adjustment.quantityAfter()).isEqualTo(100);
            assertThat(adjustment.action()).isEqualTo(new ReasonedAction("重新點數為 100", STAMP));
        });
    }

    @Test
    @DisplayName("驗收數量可以調低，但不能低於已上架數量")
    void neverLowersAcceptedBelowPutaway() {
        InboundOrder order = inspectedOrder(98);
        order.confirmPutaway(TRUCK_1, putaway("A", 60), null, IdGenerator.nextId());

        assertRejected(
                () -> order.adjustAcceptedQuantity(TRUCK_1, IdGenerator.nextId(), "A", 59, null, reason("點錯")),
                InboundErrorCode.ACCEPTED_BELOW_PUTAWAY);

        order.adjustAcceptedQuantity(TRUCK_1, IdGenerator.nextId(), "A", 60, null, reason("點錯"));
        assertThat(truck(order, TRUCK_1).status()).isEqualTo(ArrivalStatus.STOCK_UPDATING);
    }

    @Test
    @DisplayName("因到齊而自動結束後調低數量，必須重新決定還會不會再送")
    void asksAgainWhenAnAdjustmentMakesItShort() {
        InboundOrder order = inspectedOrder(100);
        assertThat(order.receivingClosure().type()).isEqualTo(ReceivingClosureType.ALL_RECEIVED);

        assertRejected(
                () -> order.adjustAcceptedQuantity(TRUCK_1, IdGenerator.nextId(), "A", 90, null, reason("點錯")),
                InboundErrorCode.REMAINING_DECISION_REQUIRED);

        InboundOrder reopened = inspectedOrder(100);
        reopened.adjustAcceptedQuantity(TRUCK_1, IdGenerator.nextId(), "A", 90, true, reason("點錯"));
        assertThat(reopened.status()).isEqualTo(InboundOrderStatus.PARTIALLY_ARRIVED);
    }

    @Test
    @DisplayName("剩餘良品無法上架時填原因提前結束，之後不能再上架")
    void closesPutawayEarly() {
        InboundOrder order = inspectedOrder(98);
        Putaway stored = putaway("A", 95);
        order.confirmPutaway(TRUCK_1, stored, null, IdGenerator.nextId());
        order.closePutaway(TRUCK_1, reason("搬運破損 3 箱"));

        assertRejected(
                () -> order.confirmPutaway(TRUCK_1, putaway("A", 3), null, IdGenerator.nextId()),
                InboundErrorCode.ARRIVAL_STATE_INVALID);
        order.confirmStocked(stored.id(), STAMP);
        assertThat(order.status()).isEqualTo(InboundOrderStatus.COMPLETED);
    }

    @Test
    @DisplayName("入庫單沒有的商品不能驗收；這車沒驗收的商品不能上架")
    void rejectsUnknownSkus() {
        InboundOrder order = order(line("A", 100), line("B", 50));
        order.confirmArrival(TRUCK_1, STAMP);
        assertRejected(
                () -> order.completeInspection(TRUCK_1, List.of(inspected("C", 1, 0)), true, STAMP),
                InboundErrorCode.SKU_NOT_IN_ORDER);
        order.completeInspection(TRUCK_1, List.of(inspected("A", 100, 0)), true, STAMP);
        assertRejected(
                () -> order.confirmPutaway(TRUCK_1, putaway("B", 1), "多的", IdGenerator.nextId()),
                InboundErrorCode.SKU_NOT_ACCEPTED);
    }

    @Test
    @DisplayName("重送相同的到倉、驗收與上架不會重複記錄；同編號但內容不同會被拒絕")
    void ignoresResentActions() {
        InboundOrder order = inspectedOrder(98);
        order.confirmArrival(TRUCK_1, STAMP);
        order.completeInspection(TRUCK_1, List.of(inspected("A", 98, 0)), false, STAMP);
        Putaway stored = putaway("A", 60);
        order.confirmPutaway(TRUCK_1, stored, null, IdGenerator.nextId());
        order.confirmPutaway(TRUCK_1, stored, null, IdGenerator.nextId());

        assertThat(order.arrivals()).hasSize(1);
        assertThat(truck(order, TRUCK_1).putaways()).containsExactly(stored);
        Putaway changed =
                Putaway.confirmed(stored.id(), "A", LOCATION, stored.inDate(), stored.expiryDate(), 10, STAMP);
        assertRejected(
                () -> order.confirmPutaway(TRUCK_1, changed, null, IdGenerator.nextId()),
                InboundErrorCode.REQUEST_CONFLICT);
    }

    @Test
    @DisplayName("等到期限仍未入庫存才標示需要處理；重試會重新起算，已入庫存的不受影響")
    void marksOverdueStockUpdatesAndAllowsRetry() {
        InboundOrder order = inspectedOrder(100);
        Putaway putaway = putaway("A", 100);
        order.confirmPutaway(TRUCK_1, putaway, null, IdGenerator.nextId());
        Instant started = STAMP.at();

        assertThat(order.retryStockUpdate(putaway.id(), new ActionStamp(started, USER)))
                .isFalse();
        order.markNeedsAttention(putaway.id(), started.minusSeconds(1), STAMP);
        assertThat(putawayStatus(order, putaway)).isEqualTo(PutawayStatus.STOCK_UPDATING);
        order.markNeedsAttention(putaway.id(), started, STAMP);
        assertThat(putawayStatus(order, putaway)).isEqualTo(PutawayStatus.NEEDS_ATTENTION);
        assertThat(order.status()).isEqualTo(InboundOrderStatus.RECEIVING);

        Instant retried = started.plusSeconds(3600);
        assertThat(order.retryStockUpdate(putaway.id(), new ActionStamp(retried, USER)))
                .isTrue();
        order.markNeedsAttention(putaway.id(), started, STAMP);
        assertThat(putawayStatus(order, putaway)).isEqualTo(PutawayStatus.STOCK_UPDATING);

        order.confirmStocked(putaway.id(), STAMP);
        order.markNeedsAttention(putaway.id(), retried, STAMP);
        assertThat(order.retryStockUpdate(putaway.id(), new ActionStamp(retried, USER)))
                .isFalse();
        assertThat(order.status()).isEqualTo(InboundOrderStatus.COMPLETED);
    }

    @Test
    @DisplayName("過了預定到倉日還沒有車到倉才算逾期；逾期仍可到倉")
    void isOverdueOnlyWhileAwaitingTheFirstTruck() {
        InboundOrder order = order(line("A", 100));
        assertThat(order.isOverdue(order.expectedArrivalDate())).isFalse();
        LocalDate nextDay = order.expectedArrivalDate().plusDays(1);
        assertThat(order.isOverdue(nextDay)).isTrue();

        order.confirmArrival(TRUCK_1, STAMP);
        assertThat(order.isOverdue(nextDay)).isFalse();
    }

    @Test
    @DisplayName("還沒有貨上架前可以重新驗收：以新的結果取代，上次多點的商品改為 0；開始上架後不行")
    void reinspectsBeforeAnyPutaway() {
        InboundOrder order = order(line("A", 100), line("B", 50));
        order.confirmArrival(TRUCK_1, STAMP);
        assertRejected(
                () -> order.reinspect(TRUCK_1, List.of(inspected("A", 1, 0)), true, reason("還沒驗收")),
                InboundErrorCode.ARRIVAL_STATE_INVALID);
        order.completeInspection(TRUCK_1, List.of(inspected("A", 90, 0)), true, STAMP);

        order.reinspect(TRUCK_1, List.of(inspected("B", 50, 1)), true, reason("商品看錯"));

        assertThat(truck(order, TRUCK_1).lines()).containsExactly(inspected("A", 0, 0), inspected("B", 50, 1));
        assertThat(truck(order, TRUCK_1).status()).isEqualTo(ArrivalStatus.AWAITING_PUTAWAY);
        assertRejected(
                () -> order.reinspect(TRUCK_1, List.of(inspected("C", 1, 0)), true, reason("看錯")),
                InboundErrorCode.SKU_NOT_IN_ORDER);

        order.confirmPutaway(TRUCK_1, putaway("B", 10), null, IdGenerator.nextId());
        assertRejected(
                () -> order.reinspect(TRUCK_1, List.of(inspected("A", 90, 0)), true, reason("又看錯")),
                InboundErrorCode.ARRIVAL_STATE_INVALID);
    }

    @Test
    @DisplayName("全部誤填成不良時也能重新驗收；因到齊而自動結束後變少，必須重新決定還會不會再送")
    void reinspectionDecidesAgainWhetherMoreIsExpected() {
        InboundOrder damaged = order(line("A", 100));
        damaged.confirmArrival(TRUCK_1, STAMP);
        damaged.completeInspection(TRUCK_1, List.of(inspected("A", 0, 100)), false, STAMP);
        assertThat(damaged.status()).isEqualTo(InboundOrderStatus.CLOSED_WITHOUT_STOCK);
        damaged.reinspect(TRUCK_1, List.of(inspected("A", 100, 0)), null, reason("良品與不良填反"));
        assertThat(damaged.status()).isEqualTo(InboundOrderStatus.RECEIVING);

        InboundOrder complete = inspectedOrder(100);
        assertRejected(
                () -> complete.reinspect(TRUCK_1, List.of(inspected("A", 80, 0)), null, reason("點錯")),
                InboundErrorCode.REMAINING_DECISION_REQUIRED);
        InboundOrder reopened = inspectedOrder(100);
        reopened.reinspect(TRUCK_1, List.of(inspected("A", 80, 0)), true, reason("點錯"));
        assertThat(reopened.receivingClosure()).isNull();
        assertThat(reopened.status()).isEqualTo(InboundOrderStatus.PARTIALLY_ARRIVED);
    }

    @Test
    @DisplayName("每個動作都留下誰在何時做了什麼、改前與改後、原因；重送而沒有改變時不留")
    void recordsEveryChange() {
        InboundOrder order = order(line("A", 100));
        order.updateNote("易碎", STAMP);
        order.updateNote("易碎", STAMP);
        order.confirmArrival(TRUCK_2, STAMP);
        order.withdrawArrival(TRUCK_2, STAMP);
        order.withdrawArrival(TRUCK_2, STAMP);
        order.confirmArrival(TRUCK_1, STAMP);
        order.completeInspection(TRUCK_1, List.of(inspected("A", 90, 10)), true, STAMP);
        order.completeInspection(TRUCK_1, List.of(inspected("A", 90, 10)), true, STAMP);
        order.reinspect(TRUCK_1, List.of(inspected("A", 100, 10)), null, reason("少點一排"));
        order.reinspect(TRUCK_1, List.of(inspected("A", 100, 10)), null, reason("少點一排"));
        order.adjustAcceptedQuantity(TRUCK_1, IdGenerator.nextId(), "A", 95, true, reason("破損"));
        Putaway putaway = putaway("A", 96);
        order.confirmPutaway(TRUCK_1, putaway, "多一箱", IdGenerator.nextId());
        order.confirmPutaway(TRUCK_1, putaway, "多一箱", IdGenerator.nextId());
        order.markNeedsAttention(putaway.id(), STAMP.at(), SYSTEM);
        order.retryStockUpdate(putaway.id(), STAMP);
        order.confirmStocked(putaway.id(), SYSTEM);
        order.confirmStocked(putaway.id(), SYSTEM);
        order.closeReceiving(reason("不送了"));

        List<InboundOrderRecord> records = order.takeNewRecords();
        assertThat(records)
                .extracting(InboundOrderRecord::type)
                .containsExactly(
                        InboundRecordType.ORDER_CREATED,
                        InboundRecordType.NOTE_CHANGED,
                        InboundRecordType.ARRIVAL_CONFIRMED,
                        InboundRecordType.ARRIVAL_WITHDRAWN,
                        InboundRecordType.ARRIVAL_CONFIRMED,
                        InboundRecordType.INSPECTED,
                        InboundRecordType.REINSPECTED,
                        InboundRecordType.RECEIVING_CLOSED,
                        InboundRecordType.ACCEPTED_QUANTITY_ADJUSTED,
                        InboundRecordType.RECEIVING_REOPENED,
                        InboundRecordType.ACCEPTED_QUANTITY_ADJUSTED,
                        InboundRecordType.PUTAWAY_CONFIRMED,
                        InboundRecordType.STOCK_UPDATE_OVERDUE,
                        InboundRecordType.STOCK_UPDATE_RETRIED,
                        InboundRecordType.STOCK_UPDATED,
                        InboundRecordType.RECEIVING_CLOSED);
        assertThat(records.get(1).changes()).containsExactly(new RecordedChange(RecordedField.NOTE, null, null, "易碎"));
        assertThat(records.get(5).changes())
                .containsExactly(
                        new RecordedChange(RecordedField.ACCEPTED_QUANTITY, "A", null, "90"),
                        new RecordedChange(RecordedField.DAMAGED_QUANTITY, "A", null, "10"));
        InboundOrderRecord reinspected = records.get(6);
        assertThat(reinspected.changes())
                .containsExactly(new RecordedChange(RecordedField.ACCEPTED_QUANTITY, "A", "90", "100"));
        assertThat(reinspected.reason()).isEqualTo("少點一排");
        assertThat(reinspected.stamp()).isEqualTo(STAMP);
        assertThat(reinspected.arrivalId()).isEqualTo(TRUCK_1);
        assertThat(records.get(9).changes())
                .containsExactly(new RecordedChange(RecordedField.RECEIVING_CLOSURE, null, "ALL_RECEIVED", null));
        assertThat(records.get(10).reason()).isEqualTo("多一箱");
        assertThat(records.get(14).putawayId()).isEqualTo(putaway.id());
        assertThat(records.get(14).stamp()).isEqualTo(SYSTEM);
        assertThat(order.takeNewRecords()).isEmpty();
    }

    @Test
    @DisplayName("沒有商品、商品重複或驗收數量都是 0 時拒絕")
    void rejectsIncompleteInput() {
        assertThatIllegalArgumentException().isThrownBy(InboundOrderTest::order);
        assertThatIllegalArgumentException().isThrownBy(() -> order(line("A", 1), line("A", 2)));
        InboundOrder order = order(line("A", 100));
        order.confirmArrival(TRUCK_1, STAMP);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> order.completeInspection(TRUCK_1, List.of(inspected("A", 0, 0)), true, STAMP));
    }

    private static PutawayStatus putawayStatus(InboundOrder order, Putaway putaway) {
        return order.putaway(putaway.id()).orElseThrow().status();
    }

    private static InboundOrder inspectedOrder(int acceptedQuantity) {
        InboundOrder order = order(line("A", 100));
        order.confirmArrival(TRUCK_1, STAMP);
        order.completeInspection(TRUCK_1, List.of(inspected("A", acceptedQuantity, 0)), false, STAMP);
        return order;
    }

    private static InboundOrder order(InboundOrderLine... lines) {
        return InboundOrder.create(
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                "PO-1",
                LocalDate.of(2026, 12, 26),
                List.of(lines),
                null,
                STAMP);
    }

    private static InboundOrderLine line(String skuCode, int quantity) {
        return new InboundOrderLine(skuCode, quantity);
    }

    private static ArrivalLine inspected(String skuCode, int accepted, int damaged) {
        return new ArrivalLine(skuCode, accepted, damaged);
    }

    private static Putaway putaway(String skuCode, int quantity) {
        return Putaway.confirmed(
                IdGenerator.nextId(),
                skuCode,
                LOCATION,
                LocalDate.of(2026, 12, 26),
                LocalDate.of(2027, 12, 26),
                quantity,
                STAMP);
    }

    private static ReasonedAction reason(String reason) {
        return new ReasonedAction(reason, STAMP);
    }

    private static Arrival truck(InboundOrder order, UUID arrivalId) {
        return order.arrival(arrivalId).orElseThrow();
    }

    private static void assertRejected(ThrowingCallable action, InboundErrorCode errorCode) {
        assertThatThrownBy(action)
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        rejection -> assertThat(rejection.errorCode()).isEqualTo(errorCode));
    }
}

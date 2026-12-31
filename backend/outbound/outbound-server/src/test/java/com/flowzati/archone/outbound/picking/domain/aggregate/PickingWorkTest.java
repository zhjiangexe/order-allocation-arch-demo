package com.flowzati.archone.outbound.picking.domain.aggregate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.foundation.error.BusinessException;
import com.flowzati.archone.foundation.error.ErrorCode;
import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import com.flowzati.archone.outbound.picking.domain.enums.PickTaskStatus;
import com.flowzati.archone.outbound.picking.domain.enums.PickingErrorCode;
import com.flowzati.archone.outbound.picking.domain.enums.PickingWorkStatus;
import com.flowzati.archone.outbound.picking.domain.valueobject.PickConfirmation;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class PickingWorkTest {

    private static final Instant T0 = Instant.parse("2027-01-04T01:00:00Z");
    private static final UUID ANN = id(101);
    private static final UUID BEN = id(102);
    private static final UUID LOCATION = id(7);
    private static final LocalDate EXPIRY = LocalDate.of(2027, 6, 30);

    private final PickTask tea = new PickTask(id(4), id(5), id(6), "SKU-TEA", LOCATION, 3, EXPIRY, false);
    private final PickTask dumpling = new PickTask(id(8), id(9), id(10), "SKU-DUMPLING", id(11), 2, null, false);
    private final PickingWork work = new PickingWork(id(1), id(2), List.of(tea, dumpling));

    @Test
    void isHeldByWhoeverStartsIt() {
        assertThat(work.start(ANN, T0)).isTrue();

        assertThat(work.status()).isEqualTo(PickingWorkStatus.IN_PROGRESS);
        assertThat(work.pickerId()).isEqualTo(ANN);
        assertThat(work.startedAt()).isEqualTo(T0);
        assertThat(work.isUnstarted()).isFalse();
    }

    @Test
    void startingAgainByTheSamePickerChangesNothing() {
        work.start(ANN, T0);

        assertThat(work.start(ANN, T0.plusSeconds(60))).isFalse();
        assertThat(work.startedAt()).isEqualTo(T0);
    }

    @Test
    void cannotBeStartedByAnotherPickerWhileHeld() {
        work.start(ANN, T0);

        assertRejected(() -> work.start(BEN, T0.plusSeconds(60)), PickingErrorCode.HELD_BY_ANOTHER_PICKER);
        assertThat(work.pickerId()).isEqualTo(ANN);
    }

    @Test
    void cannotConfirmBeforeAnyoneStarts() {
        assertRejected(() -> work.confirmPick(tea.id(), scanned(ANN, tea)), PickingErrorCode.NOT_STARTED);
    }

    @Test
    void completesWhenEveryTaskIsConfirmedAndRemembersWhoPickedEach() {
        work.start(ANN, T0);

        work.confirmPick(tea.id(), scanned(ANN, tea));
        assertThat(work.status()).isEqualTo(PickingWorkStatus.IN_PROGRESS);
        work.confirmPick(dumpling.id(), scanned(ANN, dumpling));

        assertThat(work.status()).isEqualTo(PickingWorkStatus.COMPLETED);
        assertThat(tea.status()).isEqualTo(PickTaskStatus.PICKED);
        assertThat(tea.pickedBy()).isEqualTo(ANN);
        assertThat(tea.pickedQuantity()).isEqualTo(3);
    }

    @Test
    void rejectsAScanOfAnotherLocation() {
        work.start(ANN, T0);

        assertRejected(
                () -> work.confirmPick(tea.id(), confirmation(ANN, id(99), "SKU-TEA", 3, false, null, null)),
                PickingErrorCode.WRONG_LOCATION);
        assertThat(tea.status()).isEqualTo(PickTaskStatus.PENDING);
    }

    @Test
    void rejectsAScanOfAnotherSku() {
        work.start(ANN, T0);

        assertRejected(
                () -> work.confirmPick(tea.id(), confirmation(ANN, LOCATION, "SKU-DUMPLING", 3, false, null, null)),
                PickingErrorCode.WRONG_SKU);
        assertThat(tea.status()).isEqualTo(PickTaskStatus.PENDING);
    }

    @Test
    void requiresScansUnlessAReasonSaysWhyTheyCannotBeScanned() {
        work.start(ANN, T0);

        assertRejected(
                () -> work.confirmPick(tea.id(), confirmation(ANN, LOCATION, null, 3, false, null, null)),
                PickingErrorCode.SCAN_REQUIRED);

        work.confirmPick(tea.id(), confirmation(ANN, null, null, 3, false, null, " 標籤破損 "));

        assertThat(tea.status()).isEqualTo(PickTaskStatus.PICKED);
        assertThat(tea.unscannableReason()).isEqualTo("標籤破損");
    }

    @Test
    void stillRejectsAWrongScanWhenAReasonIsGiven() {
        work.start(ANN, T0);

        assertRejected(
                () -> work.confirmPick(tea.id(), confirmation(ANN, id(99), null, 3, false, null, "商品條碼糊掉")),
                PickingErrorCode.WRONG_LOCATION);
    }

    @Test
    void requiresTheExpiryToBeConfirmedWhenTheLocationHoldsSeveral() {
        PickTask mixed = new PickTask(id(4), id(5), id(6), "SKU-TEA", LOCATION, 3, EXPIRY, true);
        PickingWork mixedWork = new PickingWork(id(1), id(2), List.of(mixed));
        mixedWork.start(ANN, T0);

        assertRejected(
                () -> mixedWork.confirmPick(mixed.id(), confirmation(ANN, LOCATION, "SKU-TEA", 3, false, EXPIRY, null)),
                PickingErrorCode.EXPIRY_NOT_CONFIRMED);
        assertRejected(
                () -> mixedWork.confirmPick(
                        mixed.id(), confirmation(ANN, LOCATION, "SKU-TEA", 3, true, EXPIRY.plusDays(1), null)),
                PickingErrorCode.EXPIRY_NOT_CONFIRMED);

        mixedWork.confirmPick(mixed.id(), confirmation(ANN, LOCATION, "SKU-TEA", 3, true, EXPIRY, null));

        assertThat(mixedWork.status()).isEqualTo(PickingWorkStatus.COMPLETED);
    }

    @Test
    void requiresConfirmingStockWithoutAnExpiryWhenTheLocationAlsoHoldsDatedStock() {
        PickTask mixed = new PickTask(id(4), id(5), id(6), "SKU-TEA", LOCATION, 3, null, true);
        PickingWork mixedWork = new PickingWork(id(1), id(2), List.of(mixed));
        mixedWork.start(ANN, T0);

        assertRejected(
                () -> mixedWork.confirmPick(mixed.id(), confirmation(ANN, LOCATION, "SKU-TEA", 3, false, null, null)),
                PickingErrorCode.EXPIRY_NOT_CONFIRMED);

        mixedWork.confirmPick(mixed.id(), confirmation(ANN, LOCATION, "SKU-TEA", 3, true, null, null));

        assertThat(mixed.status()).isEqualTo(PickTaskStatus.PICKED);
    }

    @Test
    void confirmingTheSameTaskAgainKeepsTheFirstConfirmation() {
        work.start(ANN, T0);
        work.confirmPick(tea.id(), scanned(ANN, tea));

        work.confirmPick(tea.id(), confirmation(BEN, id(99), "OTHER", 1, false, null, null));

        assertThat(tea.pickedQuantity()).isEqualTo(3);
        assertThat(tea.pickedBy()).isEqualTo(ANN);
        assertThat(tea.confirmedAt()).isEqualTo(T0.plusSeconds(30));
    }

    @Test
    void anotherPickerTakesOverAndThePreviousOneCanNoLongerConfirm() {
        work.start(ANN, T0);
        work.confirmPick(tea.id(), scanned(ANN, tea));

        assertThat(work.takeOver(BEN)).isTrue();
        assertThat(work.takeOver(BEN)).isFalse();

        assertRejected(
                () -> work.confirmPick(dumpling.id(), scanned(ANN, dumpling)), PickingErrorCode.HELD_BY_ANOTHER_PICKER);
        work.confirmPick(dumpling.id(), scanned(BEN, dumpling));
        assertThat(tea.pickedBy()).isEqualTo(ANN);
        assertThat(dumpling.pickedBy()).isEqualTo(BEN);
        assertThat(work.startedAt()).isEqualTo(T0);
    }

    @Test
    void cannotBeTakenOverBeforeItStartsOrAfterItEnds() {
        assertRejected(() -> work.takeOver(BEN), PickingErrorCode.NOT_STARTED);

        work.start(ANN, T0);
        work.confirmPick(tea.id(), scanned(ANN, tea));
        work.confirmPick(dumpling.id(), scanned(ANN, dumpling));

        assertRejected(() -> work.takeOver(BEN), PickingErrorCode.CLOSED);
    }

    @Test
    void stopsAcceptingPicksOnceCancelled() {
        work.start(ANN, T0);
        work.confirmPick(tea.id(), scanned(ANN, tea));
        work.completeCancellationRecovery();

        assertRejected(() -> work.confirmPick(dumpling.id(), scanned(ANN, dumpling)), PickingErrorCode.CLOSED);
        assertThat(dumpling.status()).isEqualTo(PickTaskStatus.CANCELLED);
        assertThat(tea.status()).isEqualTo(PickTaskStatus.PICKED);
    }

    private static PickConfirmation scanned(UUID picker, PickTask task) {
        return confirmation(
                picker,
                task.sourceLocationId(),
                task.skuCode(),
                task.requestedQuantity(),
                false,
                task.expiryDate(),
                null);
    }

    private static PickConfirmation confirmation(
            UUID picker,
            UUID locationId,
            String skuCode,
            int quantity,
            boolean expiryConfirmed,
            LocalDate expiryDate,
            String unscannableReason) {
        return new PickConfirmation(
                picker,
                locationId,
                skuCode,
                quantity,
                expiryConfirmed,
                expiryDate,
                unscannableReason,
                T0.plusSeconds(30));
    }

    private static void assertRejected(ThrowingCallable action, ErrorCode expected) {
        assertThatThrownBy(action)
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(expected));
    }

    private static UUID id(long value) {
        return new UUID(0, value);
    }
}

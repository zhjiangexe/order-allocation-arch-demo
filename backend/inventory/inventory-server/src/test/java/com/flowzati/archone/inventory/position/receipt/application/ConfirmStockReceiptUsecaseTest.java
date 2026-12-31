package com.flowzati.archone.inventory.position.receipt.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.balance.application.event.StockAvailabilityIncreased;
import com.flowzati.archone.inventory.balance.application.port.StockAvailabilityIncreasedPublisher;
import com.flowzati.archone.inventory.balance.application.store.StockRecordStore;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecord;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecordChange;
import com.flowzati.archone.inventory.movement.application.event.StockReceiptConfirmed;
import com.flowzati.archone.inventory.movement.application.invocation.ConfirmStockReceiptCommand;
import com.flowzati.archone.inventory.movement.application.port.StockReceiptConfirmedPublisher;
import com.flowzati.archone.inventory.movement.application.service.InboundReceiptCompletionService;
import com.flowzati.archone.inventory.movement.application.service.InboundReceiptRegistrationService;
import com.flowzati.archone.inventory.movement.application.store.StockReceiptRequestStore;
import com.flowzati.archone.inventory.movement.application.usecase.ConfirmStockReceiptUsecase;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.valueobject.ReceivingBatchIdentity;
import com.flowzati.archone.inventory.position.onhand.testsupport.StockFixtures;
import com.flowzati.archone.inventory.testsupport.InventoryFixtures;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

@DisplayName("確認一段式收貨並發布庫存可用事實")
class ConfirmStockReceiptUsecaseTest {

    private static final String SKU = "SKU-1";
    private static final Instant NOW = Instant.parse("2026-07-21T23:00:00Z");

    private StockReceiptRequestStore stockReceiptRequestStore;
    private InboundReceiptRegistrationService inboundReceiptRegistrationService;
    private InboundReceiptCompletionService inboundReceiptCompletionService;
    private StockAvailabilityIncreasedPublisher availabilityPublisher;
    private StockReceiptConfirmedPublisher receiptConfirmedPublisher;
    private StockRecordStore stockRecordStore;
    private ConfirmStockReceiptUsecase usecase;

    @BeforeEach
    void setUp() {
        stockReceiptRequestStore = mock(StockReceiptRequestStore.class);
        when(stockReceiptRequestStore.claimIfNew(any())).thenReturn(true);
        inboundReceiptRegistrationService = mock(InboundReceiptRegistrationService.class);
        inboundReceiptCompletionService = mock(InboundReceiptCompletionService.class);
        availabilityPublisher = mock(StockAvailabilityIncreasedPublisher.class);
        receiptConfirmedPublisher = mock(StockReceiptConfirmedPublisher.class);
        stockRecordStore = mock(StockRecordStore.class);
        usecase = new ConfirmStockReceiptUsecase(
                stockReceiptRequestStore,
                stockRecordStore,
                InventoryFixtures.businessClock(Clock.fixed(NOW, ZoneId.of("UTC")), "Asia/Taipei"),
                inboundReceiptRegistrationService,
                inboundReceiptCompletionService,
                availabilityPublisher,
                receiptConfirmedPublisher);
    }

    @Test
    @DisplayName("同一交易依序記錄、完成 inbound movement，再發布可用庫存事實")
    void shouldCompleteInboundMovementBeforePublishingAvailability() {
        ConfirmStockReceiptCommand command = command();
        StockMove move = inboundMove(command.quantity());
        when(inboundReceiptRegistrationService.register(
                        command.facilityId(),
                        command.ownerId(),
                        InventoryFixtures.LOCATION_ID,
                        SKU,
                        command.quantity(),
                        NOW))
                .thenReturn(List.of(move));
        List<StockRecordChange> changes = List.of(new StockRecordChange(
                IdGenerator.nextId(),
                command.locationId(),
                SKU,
                command.inDate(),
                command.expiryDate(),
                0,
                command.quantity()));
        when(inboundReceiptCompletionService.complete(any(), any(), any())).thenReturn(changes);

        usecase.execute(command);

        verify(stockRecordStore)
                .save(StockRecord.received(
                        command.receiptId(),
                        command.ownerId(),
                        command.inboundOrderId(),
                        changes,
                        NOW,
                        command.userId()));

        InOrder order =
                inOrder(inboundReceiptRegistrationService, inboundReceiptCompletionService, availabilityPublisher);
        order.verify(inboundReceiptRegistrationService)
                .register(
                        command.facilityId(),
                        command.ownerId(),
                        InventoryFixtures.LOCATION_ID,
                        SKU,
                        command.quantity(),
                        NOW);
        order.verify(inboundReceiptCompletionService)
                .complete(List.of(move), new ReceivingBatchIdentity(command.inDate(), command.expiryDate()), NOW);
        ArgumentCaptor<StockAvailabilityIncreased> increase = ArgumentCaptor.forClass(StockAvailabilityIncreased.class);
        order.verify(availabilityPublisher).publish(increase.capture());
        assertThat(increase.getValue())
                .isEqualTo(new StockAvailabilityIncreased(
                        command.ownerId(),
                        command.facilityId(),
                        InventoryFixtures.LOCATION_ID,
                        command.sku(),
                        command.quantity(),
                        NOW));
        verify(receiptConfirmedPublisher).publish(confirmed(command));
    }

    @Test
    @DisplayName("指定位置不屬於 Facility 時拒絕收貨，且不建立任何 movement")
    void shouldRejectALocationOutsideTheFacility() {
        ConfirmStockReceiptCommand command = command();
        when(inboundReceiptRegistrationService.register(
                        command.facilityId(),
                        command.ownerId(),
                        command.locationId(),
                        command.sku(),
                        command.quantity(),
                        NOW))
                .thenThrow(new IllegalArgumentException("Stock location " + command.locationId()
                        + " does not belong to facility " + command.facilityId()));

        assertThatThrownBy(() -> usecase.execute(command))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not belong to facility");

        verifyNoInteractions(inboundReceiptCompletionService, availabilityPublisher, receiptConfirmedPublisher);
    }

    @Test
    @DisplayName("相同收貨編號與內容重送時不再入庫，但仍再回報一次")
    void exactReplayReportsTheReceiptWithoutReceivingAgain() {
        ConfirmStockReceiptCommand command = command();
        when(stockReceiptRequestStore.claimIfNew(command)).thenReturn(false);

        usecase.execute(command);

        verifyNoInteractions(
                inboundReceiptRegistrationService,
                inboundReceiptCompletionService,
                stockRecordStore,
                availabilityPublisher);
        verify(receiptConfirmedPublisher).publish(confirmed(command));
    }

    private StockReceiptConfirmed confirmed(ConfirmStockReceiptCommand command) {
        return new StockReceiptConfirmed(
                command.receiptId(),
                command.ownerId(),
                command.facilityId(),
                command.locationId(),
                command.sku(),
                command.quantity(),
                NOW);
    }

    private ConfirmStockReceiptCommand command() {
        return new ConfirmStockReceiptCommand(
                IdGenerator.nextId(),
                InventoryFixtures.OWNER_ID,
                InventoryFixtures.FACILITY_ID,
                InventoryFixtures.LOCATION_ID,
                SKU,
                StockFixtures.ARRIVED_ON,
                StockFixtures.EXPIRES_ON,
                10,
                IdGenerator.nextId(),
                IdGenerator.nextId());
    }

    private StockMove inboundMove(int quantity) {
        return StockMove.confirmed(
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                InventoryFixtures.OWNER_ID,
                SKU,
                InventoryFixtures.SUPPLIERS_LOCATION_ID,
                InventoryFixtures.LOCATION_ID,
                quantity,
                NOW);
    }
}

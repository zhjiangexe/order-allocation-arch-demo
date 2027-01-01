package com.flowzati.archone.inventory.movement.cancellation.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.balance.application.event.StockAvailabilityIncreased;
import com.flowzati.archone.inventory.balance.application.port.StockAvailabilityIncreasedPublisher;
import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.application.store.StockRecordStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecord;
import com.flowzati.archone.inventory.location.application.store.StockLocationStore;
import com.flowzati.archone.inventory.location.domain.entity.StockLocation;
import com.flowzati.archone.inventory.location.domain.enums.LocationUsageType;
import com.flowzati.archone.inventory.movement.application.invocation.PutBackStockCommand;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import com.flowzati.archone.inventory.movement.application.store.PutbackHoldStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveLineStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.application.usecase.PutBackStockUsecase;
import com.flowzati.archone.inventory.movement.domain.valueobject.PutbackHold;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PutBackStockUsecaseTest {

    private static final UUID OPERATION_ID = new UUID(0, 1);
    private static final UUID PICK_TASK_ID = new UUID(0, 2);
    private static final UUID QUANT_ID = new UUID(0, 3);
    private static final UUID OWNER_ID = new UUID(0, 4);
    private static final UUID FACILITY_ID = new UUID(0, 5);
    private static final UUID SOURCE_LOCATION_ID = new UUID(0, 6);
    private static final UUID OTHER_LOCATION_ID = new UUID(0, 7);
    private static final UUID PUTBACK_ID = new UUID(0, 8);
    private static final UUID USER_ID = new UUID(0, 9);
    private static final LocalDate TODAY = LocalDate.parse("2026-08-27");
    private static final Instant NOW = Instant.parse("2026-08-27T09:00:00Z");

    private final PutbackHoldStore holds = mock(PutbackHoldStore.class);
    private final StockQuantStore quants = mock(StockQuantStore.class);
    private final StockLocationStore locations = mock(StockLocationStore.class);
    private final StockMoveStore moves = mock(StockMoveStore.class);
    private final StockRecordStore stockRecords = mock(StockRecordStore.class);
    private final StockOperationRecordStore operationRecords = mock(StockOperationRecordStore.class);
    private final StockAvailabilityIncreasedPublisher availability = mock(StockAvailabilityIncreasedPublisher.class);
    private final BusinessClock clock = mock(BusinessClock.class);
    private final PutBackStockUsecase usecase = new PutBackStockUsecase(
            holds,
            mock(CommittableStockStore.class),
            quants,
            locations,
            moves,
            mock(StockMoveLineStore.class),
            stockRecords,
            operationRecords,
            availability,
            clock);

    @BeforeEach
    void setUp() {
        when(clock.today()).thenReturn(TODAY);
        givenLocation(SOURCE_LOCATION_ID, FACILITY_ID);
        givenLocation(OTHER_LOCATION_ID, FACILITY_ID);
        when(quants.findByIdentity(any(), any(), any(), any(), any())).thenReturn(Optional.empty());
    }

    @Test
    void putsGoodsBackWhereTheyCameFromWithoutChangingWhatIsOnHand() {
        StockQuant quant = givenHeldQuant(null);

        usecase.execute(putBack(SOURCE_LOCATION_ID, 2));

        assertThat(quant.getOnHandQuantity()).isEqualTo(10);
        assertThat(quant.getReservedQuantity()).isEqualTo(1);
        verify(holds).updatePutBackQuantity(new PutbackHold(PICK_TASK_ID, QUANT_ID, OPERATION_ID, 3, 2));
        verify(operationRecords)
                .save(StockOperationRecord.putBack(
                        OPERATION_ID, List.of(new StockOperationRecord.Line(QUANT_ID, 2)), USER_ID));
        verify(availability)
                .publish(new StockAvailabilityIncreased(OWNER_ID, FACILITY_ID, SOURCE_LOCATION_ID, "SKU-A", 2, NOW));
        verifyNoInteractions(stockRecords, moves);
    }

    @Test
    void movesTheGoodsWhenTheyArePutBackSomewhereElse() {
        StockQuant quant = givenHeldQuant(null);

        usecase.execute(putBack(OTHER_LOCATION_ID, 3));

        assertThat(quant.getOnHandQuantity()).isEqualTo(7);
        assertThat(quant.getReservedQuantity()).isZero();
        ArgumentCaptor<StockQuant> saved = ArgumentCaptor.forClass(StockQuant.class);
        verify(quants, times(2)).save(saved.capture());
        assertThat(saved.getAllValues())
                .filteredOn(stock -> stock.getLocationId().equals(OTHER_LOCATION_ID))
                .singleElement()
                .satisfies(stock -> {
                    assertThat(stock.getOnHandQuantity()).isEqualTo(3);
                    assertThat(stock.getReservedQuantity()).isZero();
                    assertThat(stock.getInDate()).isEqualTo(quant.getInDate());
                });
        verify(stockRecords).save(any(StockRecord.class));
        verify(availability)
                .publish(new StockAvailabilityIncreased(OWNER_ID, FACILITY_ID, OTHER_LOCATION_ID, "SKU-A", 3, NOW));
    }

    @Test
    void doesNotOfferGoodsThatExpiredMeanwhile() {
        StockQuant quant = givenHeldQuant(TODAY.minusDays(1));

        usecase.execute(putBack(SOURCE_LOCATION_ID, 3));

        assertThat(quant.getReservedQuantity()).isZero();
        verifyNoInteractions(availability);
    }

    @Test
    void rejectsMoreThanIsHeldAndAnotherFacility() {
        StockQuant quant = givenHeldQuant(null);
        givenLocation(OTHER_LOCATION_ID, new UUID(0, 99));

        assertThatThrownBy(() -> usecase.execute(putBack(SOURCE_LOCATION_ID, 4)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> usecase.execute(putBack(OTHER_LOCATION_ID, 1)))
                .isInstanceOf(IllegalStateException.class);

        assertThat(quant.getOnHandQuantity()).isEqualTo(10);
        verifyNoInteractions(availability, stockRecords);
    }

    private StockQuant givenHeldQuant(LocalDate expiryDate) {
        StockQuant quant = new StockQuant(
                QUANT_ID, OWNER_ID, SOURCE_LOCATION_ID, "SKU-A", TODAY.minusDays(9), expiryDate, 10, 3, 0L);
        when(holds.lockByPickTaskId(PICK_TASK_ID))
                .thenReturn(List.of(PutbackHold.of(PICK_TASK_ID, QUANT_ID, OPERATION_ID, 3)));
        when(quants.lockByIds(List.of(QUANT_ID))).thenReturn(List.of(quant));
        return quant;
    }

    private void givenLocation(UUID locationId, UUID facilityId) {
        StockLocation location = mock(StockLocation.class);
        when(location.getId()).thenReturn(locationId);
        when(location.getFacilityId()).thenReturn(facilityId);
        when(location.getUsage()).thenReturn(LocationUsageType.INTERNAL);
        when(locations.findById(locationId)).thenReturn(Optional.of(location));
    }

    private static PutBackStockCommand putBack(UUID locationId, int quantity) {
        return new PutBackStockCommand(PUTBACK_ID, PICK_TASK_ID, locationId, quantity, NOW, USER_ID);
    }
}

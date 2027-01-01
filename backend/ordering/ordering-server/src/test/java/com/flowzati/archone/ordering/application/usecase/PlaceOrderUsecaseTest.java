package com.flowzati.archone.ordering.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.flowzati.archone.foundation.error.ApplicationRuleViolationException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.ordering.application.enums.OrderApplicationErrorCode;
import com.flowzati.archone.ordering.application.event.OrderPlaced;
import com.flowzati.archone.ordering.application.invocation.PlaceOrderCommand;
import com.flowzati.archone.ordering.application.result.OrderProductSource;
import com.flowzati.archone.ordering.application.store.OrderRecordStore;
import com.flowzati.archone.ordering.application.store.OrderStore;
import com.flowzati.archone.ordering.domain.aggregate.Order;
import com.flowzati.archone.ordering.domain.entity.OrderLine;
import com.flowzati.archone.ordering.domain.enums.DeliveryMethod;
import com.flowzati.archone.ordering.domain.enums.OrderStatus;
import com.flowzati.archone.ordering.domain.valueobject.OrderRecord;
import com.flowzati.archone.ordering.testsupport.OrderingFixtures;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PlaceOrderUsecaseTest {

    private static final Instant RECEIVED_AT = Instant.parse("2026-07-26T08:00:00Z");

    @Test
    @DisplayName("下單時應儲存訂單並發布下單 Integration Event")
    void shouldPersistOrderAndPublishIntegrationEvent() {
        OrderStore repository = mock(OrderStore.class);
        OrderRecordStore records = mock(OrderRecordStore.class);
        UUID userId = IdGenerator.nextId();
        List<OrderPlaced> events = new ArrayList<>();
        PlaceOrderUsecase usecase = new PlaceOrderUsecase(
                repository, records, carrierId -> true, (ownerId, skuCodes) -> Map.of(), fixedClock(), events::add);
        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);

        Order returnedOrder = usecase.placeOrder(new PlaceOrderCommand(
                OrderingFixtures.OWNER_ID,
                "EXT-1",
                "100",
                "台北市中正區重慶南路一段 122 號",
                java.time.LocalDate.of(2026, 8, 1),
                OrderingFixtures.DISPATCH_BY,
                OrderingFixtures.RELEASE_PRIORITY,
                OrderingFixtures.FACILITY_ID,
                DeliveryMethod.OWN_FLEET,
                null,
                null,
                userId,
                List.of(new PlaceOrderCommand.Line("SKU-1", 3, null))));

        verify(repository).save(orderCaptor.capture());
        Order persistedOrder = orderCaptor.getValue();
        verify(records).save(OrderRecord.placed(persistedOrder.getId(), userId));
        assertThat(returnedOrder).isSameAs(persistedOrder);
        assertThat(returnedOrder.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(events).singleElement().satisfies(event -> {
            assertThat(event.orderId()).isEqualTo(returnedOrder.getId());
            assertThat(event.ownerId()).isEqualTo(returnedOrder.getOwnerId());
            assertThat(event.facilityId())
                    .isEqualTo(returnedOrder.getDeliveryTerms().facilityId());
            assertThat(event.receivedAt()).isEqualTo(RECEIVED_AT);
        });
        verifyNoMoreInteractions(repository);

        // 收單時刻由 usecase 以系統時鐘寫入，不接受呼叫端提供；命令沒給上游下單時刻，訂單就
        // 不帶它，而不是被補成收單時刻。
        assertThat(persistedOrder.getReceivedAt()).isEqualTo(RECEIVED_AT);
        assertThat(persistedOrder.getPlacedAt()).isNull();
    }

    @Test
    @DisplayName("命令帶上游下單時刻時原樣保留，且與收單時刻各自獨立")
    void shouldPreserveUpstreamPlacedTime() {
        OrderStore repository = mock(OrderStore.class);
        PlaceOrderUsecase usecase = new PlaceOrderUsecase(
                repository,
                mock(OrderRecordStore.class),
                carrierId -> true,
                (ownerId, skuCodes) -> Map.of(),
                fixedClock(),
                event -> {});
        Instant upstreamPlacedAt = Instant.parse("2026-07-26T06:30:00Z");

        Order order = usecase.placeOrder(new PlaceOrderCommand(
                OrderingFixtures.OWNER_ID,
                "EXT-2",
                "100",
                "台北市中正區重慶南路一段 122 號",
                java.time.LocalDate.of(2026, 8, 1),
                OrderingFixtures.DISPATCH_BY,
                OrderingFixtures.RELEASE_PRIORITY,
                OrderingFixtures.FACILITY_ID,
                DeliveryMethod.OWN_FLEET,
                null,
                upstreamPlacedAt,
                null,
                List.of(new PlaceOrderCommand.Line("SKU-1", 3, null))));

        assertThat(order.getPlacedAt()).isEqualTo(upstreamPlacedAt);
        assertThat(order.getReceivedAt()).isAfter(upstreamPlacedAt);
    }

    private static BusinessClock fixedClock() {
        return new BusinessClock() {
            @Override
            public LocalDate today() {
                return LocalDate.of(2026, 7, 26);
            }

            @Override
            public Instant instant() {
                return RECEIVED_AT;
            }

            @Override
            public LocalDate dateOf(Instant instant) {
                return LocalDate.ofInstant(instant, ZoneOffset.UTC);
            }
        };
    }

    @Test
    @DisplayName("指定的物流商不存在或已停用時不收單")
    void rejectsAnUnavailableCarrier() {
        OrderStore repository = mock(OrderStore.class);
        PlaceOrderUsecase usecase = new PlaceOrderUsecase(
                repository,
                mock(OrderRecordStore.class),
                carrierId -> false,
                (ownerId, skuCodes) -> Map.of(),
                fixedClock(),
                event -> {});

        assertThatThrownBy(() -> usecase.placeOrder(new PlaceOrderCommand(
                        OrderingFixtures.OWNER_ID,
                        "EXT-3",
                        "100",
                        "台北市中正區重慶南路一段 122 號",
                        java.time.LocalDate.of(2026, 8, 1),
                        OrderingFixtures.DISPATCH_BY,
                        OrderingFixtures.RELEASE_PRIORITY,
                        OrderingFixtures.FACILITY_ID,
                        DeliveryMethod.CARRIER,
                        IdGenerator.nextId(),
                        null,
                        null,
                        List.of(new PlaceOrderCommand.Line("SKU-1", 3, null)))))
                .isInstanceOfSatisfying(
                        ApplicationRuleViolationException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(OrderApplicationErrorCode.CARRIER_NOT_AVAILABLE));
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("怎麼送與物流商互相矛盾時，先被當成無效的請求，而不是物流商無法使用")
    void rejectsContradictoryDeliveryBeforeLookingUpTheCarrier() {
        OrderStore repository = mock(OrderStore.class);
        PlaceOrderUsecase usecase = new PlaceOrderUsecase(
                repository,
                mock(OrderRecordStore.class),
                carrierId -> false,
                (ownerId, skuCodes) -> Map.of(),
                fixedClock(),
                event -> {});

        assertThatThrownBy(() -> usecase.placeOrder(new PlaceOrderCommand(
                        OrderingFixtures.OWNER_ID,
                        "EXT-4",
                        "100",
                        "台北市中正區重慶南路一段 122 號",
                        java.time.LocalDate.of(2026, 8, 1),
                        OrderingFixtures.DISPATCH_BY,
                        OrderingFixtures.RELEASE_PRIORITY,
                        OrderingFixtures.FACILITY_ID,
                        DeliveryMethod.OWN_FLEET,
                        IdGenerator.nextId(),
                        null,
                        null,
                        List.of(new PlaceOrderCommand.Line("SKU-1", 3, null)))))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("沒有指定就用商品的設定，指定了用訂單的；都固定在訂單上")
    void fixesRemainingDaysOnTheOrder() {
        Order order = place(
                Map.of(
                        "SKU-1", new OrderProductSource("SKU-1", true, 30),
                        "SKU-2", new OrderProductSource("SKU-2", false, 0)),
                new PlaceOrderCommand.Line("SKU-1", 3, null),
                new PlaceOrderCommand.Line("SKU-1", 3, 0),
                new PlaceOrderCommand.Line("SKU-1", 3, 60),
                new PlaceOrderCommand.Line("SKU-2", 3, null));

        assertThat(order.getLines()).extracting(OrderLine::getMinRemainingDays).containsExactly(30, 0, 60, null);
    }

    @Test
    @DisplayName("沒有效期的商品，不收指定了天數的訂單")
    void rejectsRemainingDaysForProductsWithoutExpiryDate() {
        assertThatThrownBy(() -> place(
                        Map.of("SKU-2", new OrderProductSource("SKU-2", false, 0)),
                        new PlaceOrderCommand.Line("SKU-2", 3, 30)))
                .isInstanceOfSatisfying(
                        ApplicationRuleViolationException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(OrderApplicationErrorCode.PRODUCT_HAS_NO_EXPIRY_DATE));
    }

    private static Order place(Map<String, OrderProductSource> products, PlaceOrderCommand.Line... lines) {
        return new PlaceOrderUsecase(
                        mock(OrderStore.class),
                        mock(OrderRecordStore.class),
                        carrierId -> true,
                        (ownerId, skuCodes) -> products,
                        fixedClock(),
                        event -> {})
                .placeOrder(new PlaceOrderCommand(
                        OrderingFixtures.OWNER_ID,
                        "EXT-5",
                        "100",
                        "台北市中正區重慶南路一段 122 號",
                        LocalDate.of(2026, 8, 1),
                        OrderingFixtures.DISPATCH_BY,
                        OrderingFixtures.RELEASE_PRIORITY,
                        OrderingFixtures.FACILITY_ID,
                        DeliveryMethod.OWN_FLEET,
                        null,
                        null,
                        null,
                        List.of(lines)));
    }
}

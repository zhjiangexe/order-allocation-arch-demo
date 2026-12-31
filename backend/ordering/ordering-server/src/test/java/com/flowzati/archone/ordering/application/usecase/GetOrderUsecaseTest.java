package com.flowzati.archone.ordering.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.ordering.application.enums.OrderApplicationErrorCode;
import com.flowzati.archone.ordering.application.invocation.GetOrderQuery;
import com.flowzati.archone.ordering.application.store.OrderStore;
import com.flowzati.archone.ordering.domain.aggregate.Order;
import com.flowzati.archone.ordering.testsupport.OrderingFixtures;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GetOrderUsecaseTest {

    private final OrderStore repository = mock(OrderStore.class);
    private final GetOrderUsecase usecase = new GetOrderUsecase(repository);

    @Test
    @DisplayName("查詢存在的訂單時應回傳該訂單")
    void shouldReturnOrderWhenFound() {
        UUID orderId = IdGenerator.nextId();
        Order order = OrderingFixtures.pendingOrder(orderId, "SKU-1", 3, Instant.now());
        when(repository.findById(orderId)).thenReturn(Optional.of(order));

        assertThat(usecase.getOrder(new GetOrderQuery(orderId, AccessibleOwners.all())))
                .isEqualTo(order);
    }

    @Test
    @DisplayName("查詢不存在的訂單時應丟出帶有穩定代碼的 NotFoundException")
    void shouldThrowWhenOrderMissing() {
        UUID orderId = IdGenerator.nextId();
        when(repository.findById(orderId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> usecase.getOrder(new GetOrderQuery(orderId, AccessibleOwners.all())))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining(orderId.toString())
                .satisfies(exception -> assertThat(((NotFoundException) exception).errorCode())
                        .isEqualTo(OrderApplicationErrorCode.ORDER_NOT_FOUND));
    }

    @Test
    @DisplayName("訂單屬於沒有權限的貨主時，結果與訂單不存在相同")
    void hidesOrdersOfInaccessibleOwners() {
        UUID orderId = IdGenerator.nextId();
        when(repository.findById(orderId))
                .thenReturn(Optional.of(OrderingFixtures.pendingOrder(orderId, "SKU-1", 3, Instant.now())));

        assertThatThrownBy(() -> usecase.getOrder(new GetOrderQuery(orderId, AccessibleOwners.only(Set.of()))))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Order not found: " + orderId);
        assertThat(usecase.getOrder(
                        new GetOrderQuery(orderId, AccessibleOwners.only(Set.of(OrderingFixtures.OWNER_ID)))))
                .isNotNull();
    }
}

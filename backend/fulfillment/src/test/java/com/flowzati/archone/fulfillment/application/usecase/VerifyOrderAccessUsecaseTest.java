package com.flowzati.archone.fulfillment.application.usecase;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.fulfillment.application.invocation.VerifyOrderAccessCommand;
import com.flowzati.archone.ordering.api.query.OrderQueryApi;
import com.flowzati.archone.ordering.api.query.OrderQueryView;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("訂單權限")
class VerifyOrderAccessUsecaseTest {

    private static final UUID ORDER_ID = new UUID(0, 1);
    private static final UUID OWNER_ID = new UUID(0, 2);

    private final OrderQueryApi orderQueryApi = mock(OrderQueryApi.class);
    private final VerifyOrderAccessUsecase usecase = new VerifyOrderAccessUsecase(orderQueryApi);

    @Test
    @DisplayName("不限貨主時不查訂單，微服務部署不會多一次遠端呼叫")
    void skipsLookupWhenUnrestricted() {
        usecase.verify(new VerifyOrderAccessCommand(ORDER_ID, AccessibleOwners.all()));

        verifyNoInteractions(orderQueryApi);
    }

    @Test
    @DisplayName("只放行可存取貨主的訂單")
    void allowsOnlyOrdersOfAccessibleOwners() {
        OrderQueryView order = mock(OrderQueryView.class);
        when(order.ownerId()).thenReturn(OWNER_ID);
        when(orderQueryApi.get(ORDER_ID)).thenReturn(order);

        assertThatCode(() ->
                        usecase.verify(new VerifyOrderAccessCommand(ORDER_ID, AccessibleOwners.only(Set.of(OWNER_ID)))))
                .doesNotThrowAnyException();
        assertThatThrownBy(
                        () -> usecase.verify(new VerifyOrderAccessCommand(ORDER_ID, AccessibleOwners.only(Set.of()))))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Order not found: " + ORDER_ID);
    }
}

package com.flowzati.archone.inventory.movement.visibility.entrypoint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.movement.application.result.StockMoveLineView;
import com.flowzati.archone.inventory.movement.application.result.StockMoveView;
import com.flowzati.archone.inventory.movement.application.result.StockOperationHeaderView;
import com.flowzati.archone.inventory.movement.application.result.StockOperationSourceView;
import com.flowzati.archone.inventory.movement.application.result.StockOperationView;
import com.flowzati.archone.inventory.movement.application.usecase.ListConfirmedStockOperationsUsecase;
import com.flowzati.archone.inventory.movement.domain.enums.MoveState;
import com.flowzati.archone.inventory.movement.domain.enums.MovementAssignmentPolicy;
import com.flowzati.archone.inventory.movement.domain.enums.MovementSourceType;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationDirection;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
import com.flowzati.archone.inventory.movement.entrypoint.rest.StockOperationRest;
import com.flowzati.archone.support.spring.web.validation.GlobalRestExceptionHandler;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(StockOperationRest.class)
@Import(GlobalRestExceptionHandler.class)
class StockOperationRestTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ListConfirmedStockOperationsUsecase listConfirmedStockOperationsUsecase;

    @MockitoBean
    private CurrentUserAccess currentUserAccess;

    @BeforeEach
    void allowEveryOwner() {
        when(currentUserAccess.accessibleOwners()).thenReturn(AccessibleOwners.all());
    }

    @Test
    void filtersQueueByOwner() {
        UUID ownerId = IdGenerator.nextId();
        when(listConfirmedStockOperationsUsecase.list(AccessibleOwners.only(Set.of(ownerId)), 20))
                .thenReturn(List.of());
        assertThat(mvc.get().uri("/stock-operations?ownerId=" + ownerId + "&limit=20"))
                .hasStatus(200);
        verify(listConfirmedStockOperationsUsecase).list(AccessibleOwners.only(Set.of(ownerId)), 20);
    }

    @Test
    void rejectsOwnerWithoutAccess() {
        when(currentUserAccess.accessibleOwners()).thenReturn(AccessibleOwners.only(Set.of(IdGenerator.nextId())));

        assertThat(mvc.get().uri("/stock-operations?ownerId=" + IdGenerator.nextId()))
                .hasStatus(403);
        verifyNoInteractions(listConfirmedStockOperationsUsecase);
    }

    @Test
    void rejectsMalformedOwner() {
        assertThat(mvc.get().uri("/stock-operations?ownerId=invalid")).hasStatus(400);
        verifyNoInteractions(listConfirmedStockOperationsUsecase);
    }

    @Test
    void returnsCanonicalPickingQueue() {
        UUID stockOperationId = IdGenerator.nextId();
        when(listConfirmedStockOperationsUsecase.list(AccessibleOwners.all(), 20))
                .thenReturn(List.of(operation(stockOperationId)));

        var response = assertThat(mvc.get().uri("/stock-operations?state=CONFIRMED&limit=20"));

        response.hasStatus(200);
        response.bodyJson().extractingPath("$[0].operation.stockOperationId").isEqualTo(stockOperationId.toString());
        response.bodyJson().extractingPath("$[0].source.type").isEqualTo("ORDER");
        response.bodyJson().extractingPath("$[0].moves[0].sourceLineId").isEqualTo("line-1");
        response.bodyJson().extractingPath("$[0].moves[0].batches[0].quantity").isEqualTo(5);
        response.bodyJson().doesNotHavePath("$[0].moves[0].moveLines");
        verify(listConfirmedStockOperationsUsecase).list(AccessibleOwners.all(), 20);
    }

    @Test
    void rejectsUnsupportedState() {
        assertThat(mvc.get().uri("/stock-operations?state=ASSIGNED")).hasStatus(400);

        verifyNoInteractions(listConfirmedStockOperationsUsecase);
    }

    private static StockOperationView operation(UUID stockOperationId) {
        Instant now = Instant.parse("2026-08-20T08:00:00Z");
        return new StockOperationView(
                new StockOperationSourceView(
                        MovementSourceType.ORDER, IdGenerator.nextId().toString(), "PRIMARY"),
                new StockOperationHeaderView(
                        stockOperationId,
                        IdGenerator.nextId(),
                        StockOperationDirection.OUTBOUND,
                        IdGenerator.nextId(),
                        IdGenerator.nextId(),
                        IdGenerator.nextId(),
                        MovementAssignmentPolicy.SHIP_COMPLETE,
                        now,
                        now.plusSeconds(3600),
                        50,
                        StockOperationState.CONFIRMED),
                List.of(new StockMoveView(
                        IdGenerator.nextId(),
                        "line-1",
                        1,
                        "SKU-1",
                        5,
                        null,
                        MoveState.CONFIRMED,
                        now,
                        null,
                        List.of(new StockMoveLineView(
                                IdGenerator.nextId(),
                                IdGenerator.nextId(),
                                "SKU-1",
                                java.time.LocalDate.parse("2026-08-01"),
                                java.time.LocalDate.parse("2026-09-01"),
                                5)))));
    }
}

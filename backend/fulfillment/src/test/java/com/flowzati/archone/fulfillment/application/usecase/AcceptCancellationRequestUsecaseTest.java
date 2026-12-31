package com.flowzati.archone.fulfillment.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.fulfillment.application.enums.CancellationProcessState;
import com.flowzati.archone.fulfillment.application.enums.CancellationRecordType;
import com.flowzati.archone.fulfillment.application.enums.FulfillmentCancellationStatus;
import com.flowzati.archone.fulfillment.application.invocation.FulfillmentCancellationCommand;
import com.flowzati.archone.fulfillment.application.port.CancellationRequestAcceptedPublisher;
import com.flowzati.archone.fulfillment.application.state.CancellationProcess;
import com.flowzati.archone.fulfillment.application.state.CancellationRecord;
import com.flowzati.archone.fulfillment.application.store.CancellationProcessStore;
import com.flowzati.archone.fulfillment.application.store.CancellationRecordStore;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AcceptCancellationRequestUsecaseTest {
    private final UUID requestId = IdGenerator.nextId();
    private final UUID orderId = IdGenerator.nextId();
    private final Instant requestedAt = Instant.parse("2026-09-20T10:00:00Z");
    private final UUID userId = IdGenerator.nextId();
    private final FulfillmentCancellationCommand command =
            new FulfillmentCancellationCommand(requestId, orderId, requestedAt, "customer request", userId);
    private final CancellationProcessStore store = mock(CancellationProcessStore.class);
    private final CancellationRequestAcceptedPublisher publisher = mock(CancellationRequestAcceptedPublisher.class);
    private final CancellationRecordStore records = mock(CancellationRecordStore.class);
    private final AcceptCancellationRequestUsecase usecase =
            new AcceptCancellationRequestUsecase(publisher, store, records);

    @Test
    void newRequestPublishesOnce() {
        when(store.insert(any())).thenReturn(true);
        assertThat(usecase.accept(command).status()).isEqualTo(FulfillmentCancellationStatus.ACCEPTED);
        verify(publisher).publish(any());
        verify(records)
                .save(new CancellationRecord(
                        orderId, requestId, CancellationRecordType.REQUESTED, "customer request", userId));
    }

    @Test
    void replayDoesNotPublishAgain() {
        when(store.insert(any())).thenReturn(false);
        when(store.find(requestId))
                .thenReturn(Optional.of(new CancellationProcess(
                        requestId,
                        orderId,
                        requestedAt.plusNanos(100),
                        "customer request",
                        CancellationProcessState.WAITING_OUTBOUND)));
        assertThat(usecase.accept(command).status()).isEqualTo(FulfillmentCancellationStatus.ALREADY_REQUESTED);
        verifyNoInteractions(publisher, records);
    }

    @Test
    void differentPayloadConflicts() {
        when(store.insert(any())).thenReturn(false);
        when(store.find(requestId))
                .thenReturn(Optional.of(new CancellationProcess(
                        requestId, orderId, requestedAt, "another reason", CancellationProcessState.WAITING_OUTBOUND)));
        assertThat(usecase.accept(command).status()).isEqualTo(FulfillmentCancellationStatus.CONFLICT);
        verifyNoInteractions(publisher, records);
    }
}

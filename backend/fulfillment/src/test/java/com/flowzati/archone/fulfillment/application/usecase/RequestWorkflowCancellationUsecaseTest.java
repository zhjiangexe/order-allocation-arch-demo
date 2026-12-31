package com.flowzati.archone.fulfillment.application.usecase;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.fulfillment.application.enums.CancellationRecordType;
import com.flowzati.archone.fulfillment.application.enums.FulfillmentCancellationStatus;
import com.flowzati.archone.fulfillment.application.invocation.FulfillmentCancellationCommand;
import com.flowzati.archone.fulfillment.application.port.CancellationWorkflowPort;
import com.flowzati.archone.fulfillment.application.result.FulfillmentCancellationResult;
import com.flowzati.archone.fulfillment.application.state.CancellationRecord;
import com.flowzati.archone.fulfillment.application.store.CancellationRecordStore;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class RequestWorkflowCancellationUsecaseTest {

    private final UUID requestId = IdGenerator.nextId();
    private final UUID orderId = IdGenerator.nextId();
    private final UUID userId = IdGenerator.nextId();
    private final FulfillmentCancellationCommand command = new FulfillmentCancellationCommand(
            requestId, orderId, Instant.parse("2026-09-20T10:00:00Z"), "customer request", userId);
    private final CancellationRecord requested =
            new CancellationRecord(orderId, requestId, CancellationRecordType.REQUESTED, "customer request", userId);
    private final CancellationWorkflowPort port = mock(CancellationWorkflowPort.class);
    private final CancellationRecordStore records = mock(CancellationRecordStore.class);
    private final RequestWorkflowCancellationUsecase usecase = new RequestWorkflowCancellationUsecase(port, records);

    @Test
    @DisplayName("流程接受時記下誰申請與原因")
    void recordsAnAcceptedRequest() {
        answer(FulfillmentCancellationStatus.ACCEPTED, requestId);

        usecase.request(command);

        verify(records).save(requested);
        verifyNoMoreInteractions(records);
    }

    @Test
    @DisplayName("流程直接拒絕時，申請與拒絕都留下紀錄，即使流程裡還有別人較早的申請")
    void recordsARejectedRequestAndItsRejection() {
        answer(FulfillmentCancellationStatus.REJECTED, IdGenerator.nextId());

        usecase.request(command);

        verify(records).save(requested);
        verify(records).save(new CancellationRecord(orderId, requestId, CancellationRecordType.REJECTED, null, null));
        verifyNoMoreInteractions(records);
    }

    @ParameterizedTest
    @EnumSource(
            value = FulfillmentCancellationStatus.class,
            names = {"ALREADY_REQUESTED", "ALREADY_CANCELLED"})
    @DisplayName("同一次申請重送時補記；資料庫只留一筆")
    void recordsAReplayOfTheRequestInEffect(FulfillmentCancellationStatus status) {
        answer(status, requestId);

        usecase.request(command);

        verify(records).save(requested);
        verifyNoMoreInteractions(records);
    }

    @ParameterizedTest
    @EnumSource(
            value = FulfillmentCancellationStatus.class,
            names = {"ALREADY_REQUESTED", "ALREADY_CANCELLED", "CONFLICT"})
    @DisplayName("生效的是別人的申請，或內容互相矛盾時，這次什麼都沒有改變，不留紀錄")
    void recordsNothingWhenAnotherRequestIsInEffect(FulfillmentCancellationStatus status) {
        answer(status, status == FulfillmentCancellationStatus.CONFLICT ? requestId : IdGenerator.nextId());

        usecase.request(command);

        verifyNoInteractions(records);
    }

    @Test
    @DisplayName("流程沒有收到申請時不留紀錄")
    void recordsNothingWhenTheWorkflowIsUnavailable() {
        when(port.request(command)).thenThrow(new IllegalStateException("workflow unavailable"));

        assertThatThrownBy(() -> usecase.request(command)).isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(records);
    }

    private void answer(FulfillmentCancellationStatus status, UUID effectiveRequestId) {
        when(port.request(command)).thenReturn(new FulfillmentCancellationResult(status, effectiveRequestId));
    }
}

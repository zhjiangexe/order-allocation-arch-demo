package com.flowzati.archone.fulfillment.entrypoint.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.fulfillment.application.enums.FulfillmentApplicationErrorCode;
import com.flowzati.archone.fulfillment.application.enums.FulfillmentCancellationStatus;
import com.flowzati.archone.fulfillment.application.invocation.FulfillmentCancellationCommand;
import com.flowzati.archone.fulfillment.application.invocation.VerifyOrderAccessCommand;
import com.flowzati.archone.fulfillment.application.result.FulfillmentCancellationResult;
import com.flowzati.archone.fulfillment.application.usecase.AcceptCancellationRequestUsecase;
import com.flowzati.archone.fulfillment.application.usecase.VerifyOrderAccessUsecase;
import com.flowzati.archone.support.spring.web.validation.GlobalRestExceptionHandler;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResultAssert;

@WebMvcTest(EventDrivenOrderCancellationRest.class)
@Import(GlobalRestExceptionHandler.class)
@TestPropertySource(
        properties = {
            "archone.fulfillment.orchestration-mode=events",
            "archone.web.validation.message-basenames="
                    + "classpath:i18n/validation/constraints_template,"
                    + "classpath:i18n/validation/problem_detail,"
                    + "classpath:i18n/fulfillment/request_field"
        })
class EventDrivenOrderCancellationRestTest {

    private static final UUID ORDER_ID = UUID.fromString("00000000-0000-7000-8000-000000000001");
    private static final UUID REQUEST_ID = UUID.fromString("00000000-0000-7000-8000-000000000002");
    private static final Instant REQUESTED_AT = Instant.parse("2026-08-20T08:00:00Z");

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private AcceptCancellationRequestUsecase usecase;

    @MockitoBean
    private VerifyOrderAccessUsecase verifyOrderAccessUsecase;

    @MockitoBean
    private CurrentUserAccess currentUserAccess;

    @BeforeEach
    void allowEveryOwner() {
        when(currentUserAccess.accessibleOwners()).thenReturn(AccessibleOwners.all());
    }

    @Test
    @DisplayName("協調者受理取消時 HTTP 應回 202，而不是假裝補償已全部完成")
    void shouldAcceptCancellationRequest() {
        when(usecase.accept(any()))
                .thenReturn(new FulfillmentCancellationResult(FulfillmentCancellationStatus.ACCEPTED, REQUEST_ID));

        MvcTestResultAssert response = assertThat(mvc.post()
                .uri("/orders/{orderId}/cancellation-requests", ORDER_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody()));

        response.hasStatus(202);
        response.bodyJson().extractingPath("$.status").isEqualTo("ACCEPTED");
        response.bodyJson().extractingPath("$.effectiveRequestId").isEqualTo(REQUEST_ID.toString());
        response.bodyJson().doesNotHavePath("$.detail");
        verify(usecase)
                .accept(new FulfillmentCancellationCommand(
                        REQUEST_ID, ORDER_ID, REQUESTED_AT, "Customer changed mind", null));
    }

    @ParameterizedTest
    @EnumSource(
            value = FulfillmentCancellationStatus.class,
            names = {"REJECTED", "CONFLICT"})
    void shouldReportRejectedOrConflictingCancellationAsHttp409(FulfillmentCancellationStatus status) {
        when(usecase.accept(any())).thenReturn(new FulfillmentCancellationResult(status, REQUEST_ID));

        MvcTestResultAssert response = assertThat(mvc.post()
                .uri("/orders/{orderId}/cancellation-requests", ORDER_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody()));

        response.hasStatus(409);
        response.bodyJson().extractingPath("$.status").isEqualTo(status.name());
        response.bodyJson().extractingPath("$.effectiveRequestId").isEqualTo(REQUEST_ID.toString());
        response.bodyJson().doesNotHavePath("$.detail");
    }

    @Test
    @DisplayName("requestId、requestedAt 與 reason 缺少任何一項都不應進入協調流程")
    void shouldRejectAnIncompleteImmutableRequest() {
        MvcTestResultAssert response = assertThat(mvc.post()
                .uri("/orders/{orderId}/cancellation-requests", ORDER_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestId\":\"" + REQUEST_ID + "\",\"reason\":\"Customer changed mind\"}"));

        response.hasStatus(400);
        response.bodyJson().extractingPath("$.type").isEqualTo("urn:archone:problem:request-validation");
        response.bodyJson().extractingPath("$.errors[0].field").isEqualTo("requestedAt");
        response.bodyJson().extractingPath("$.errors[0].code").isEqualTo("NotNull");
        response.bodyJson().extractingPath("$.errors[0].message").isEqualTo("Cancellation request time is required");

        verifyNoInteractions(usecase);
    }

    private static String requestBody() {
        return """
          {
            "requestId": "%s",
            "requestedAt": "%s",
            "reason": "Customer changed mind"
          }
          """.formatted(REQUEST_ID, REQUESTED_AT);
    }

    @Test
    @DisplayName("沒有訂單權限時應回 404，不執行後續動作")
    void rejectsOrderWithoutAccess() {
        doThrow(new NotFoundException(FulfillmentApplicationErrorCode.ORDER_NOT_FOUND, "Order not found"))
                .when(verifyOrderAccessUsecase)
                .verify(new VerifyOrderAccessCommand(ORDER_ID, AccessibleOwners.all()));

        assertThat(mvc.post()
                        .uri("/orders/{orderId}/cancellation-requests", ORDER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody()))
                .hasStatus(404);
        verifyNoInteractions(usecase);
    }
}

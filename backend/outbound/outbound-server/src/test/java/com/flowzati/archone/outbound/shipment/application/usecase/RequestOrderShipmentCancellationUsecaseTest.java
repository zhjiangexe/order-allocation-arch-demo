package com.flowzati.archone.outbound.shipment.application.usecase;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.shipment.application.enums.OrderShipmentCancellationOutcome;
import com.flowzati.archone.outbound.shipment.application.event.OrderShipmentCancellationResolved;
import com.flowzati.archone.outbound.shipment.application.invocation.RequestOrderShipmentCancellationCommand;
import com.flowzati.archone.outbound.shipment.application.port.OrderShipmentCancellationResolvedPublisher;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentView;
import com.flowzati.archone.outbound.shipment.domain.enums.CancelShipmentStatus;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class RequestOrderShipmentCancellationUsecaseTest {

    private final GetOrderShipmentsUsecase getShipments = mock(GetOrderShipmentsUsecase.class);
    private final CancelShipmentUsecase cancelShipment = mock(CancelShipmentUsecase.class);
    private final OrderShipmentCancellationResolvedPublisher publisher =
            mock(OrderShipmentCancellationResolvedPublisher.class);
    private final RequestOrderShipmentCancellationUsecase usecase =
            new RequestOrderShipmentCancellationUsecase(getShipments, cancelShipment, publisher);

    @Test
    void noShipmentPublishesFactForOrdering() {
        RequestOrderShipmentCancellationCommand command = command();
        when(getShipments.query(command.orderId())).thenReturn(List.of());

        usecase.request(command);
        verify(publisher)
                .publish(new OrderShipmentCancellationResolved(
                        command.requestId(),
                        command.orderId(),
                        command.requestedAt(),
                        command.reason(),
                        OrderShipmentCancellationOutcome.NO_SHIPMENT));
        verifyNoInteractions(cancelShipment);
    }

    @Test
    void acceptedShipmentCancellationWaitsForShipmentCancelledFact() {
        RequestOrderShipmentCancellationCommand command = command();
        ShipmentView shipment = mock(ShipmentView.class);
        when(shipment.shipmentId()).thenReturn(IdGenerator.nextId());
        when(getShipments.query(command.orderId())).thenReturn(List.of(shipment));
        when(cancelShipment.handle(any())).thenReturn(CancelShipmentStatus.ACCEPTED);

        usecase.request(command);
        verifyNoInteractions(publisher);
    }

    @Test
    void rejectedShipmentCancellationPublishesRejection() {
        RequestOrderShipmentCancellationCommand command = command();
        ShipmentView shipment = mock(ShipmentView.class);
        when(shipment.shipmentId()).thenReturn(IdGenerator.nextId());
        when(getShipments.query(command.orderId())).thenReturn(List.of(shipment));
        when(cancelShipment.handle(any())).thenReturn(CancelShipmentStatus.REJECTED);

        usecase.request(command);

        verify(publisher)
                .publish(new OrderShipmentCancellationResolved(
                        command.requestId(),
                        command.orderId(),
                        command.requestedAt(),
                        command.reason(),
                        OrderShipmentCancellationOutcome.REJECTED));
    }

    @Test
    void multipleShipmentsPublishConflictWithoutAttemptingCancellation() {
        RequestOrderShipmentCancellationCommand command = command();
        when(getShipments.query(command.orderId()))
                .thenReturn(List.of(mock(ShipmentView.class), mock(ShipmentView.class)));

        usecase.request(command);

        verify(publisher)
                .publish(new OrderShipmentCancellationResolved(
                        command.requestId(),
                        command.orderId(),
                        command.requestedAt(),
                        command.reason(),
                        OrderShipmentCancellationOutcome.MULTIPLE_SHIPMENTS));
        verifyNoInteractions(cancelShipment);
    }

    private static RequestOrderShipmentCancellationCommand command() {
        return new RequestOrderShipmentCancellationCommand(
                IdGenerator.nextId(), IdGenerator.nextId(), Instant.parse("2026-08-24T10:00:00Z"), "customer request");
    }
}

package com.flowzati.archone.ordering.application.usecase;

import com.flowzati.archone.ordering.application.event.OrderCancellationResolved;
import com.flowzati.archone.ordering.application.invocation.CancelOrderCommand;
import com.flowzati.archone.ordering.application.port.OrderCancellationResolvedPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompleteOrderCancellationRequestUsecase {
    private final CancelOrderUsecase cancelOrder;
    private final OrderCancellationResolvedPublisher publisher;

    public CompleteOrderCancellationRequestUsecase(
            CancelOrderUsecase cancelOrder, OrderCancellationResolvedPublisher publisher) {
        this.cancelOrder = cancelOrder;
        this.publisher = publisher;
    }

    @Transactional
    public void complete(CancelOrderCommand command) {
        var status = cancelOrder.cancel(command);
        publisher.publish(
                new OrderCancellationResolved(command.requestId(), command.orderId(), status, command.cancelledAt()));
    }
}

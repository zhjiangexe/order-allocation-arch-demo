package com.flowzati.archone.ordering.entrypoint.rest;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.ordering.api.query.OrderLineQueryView;
import com.flowzati.archone.ordering.api.query.OrderQueryApi;
import com.flowzati.archone.ordering.api.query.OrderQueryView;
import com.flowzati.archone.ordering.api.query.OrderRecordQueryView;
import com.flowzati.archone.ordering.application.invocation.GetOrderQuery;
import com.flowzati.archone.ordering.application.invocation.ListOrderRecordsQuery;
import com.flowzati.archone.ordering.application.usecase.GetOrderUsecase;
import com.flowzati.archone.ordering.application.usecase.ListOrderRecordsUsecase;
import com.flowzati.archone.ordering.domain.aggregate.Order;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OrderQueryRpcRest implements OrderQueryApi {

    private final GetOrderUsecase getOrderUsecase;
    private final ListOrderRecordsUsecase listOrderRecordsUsecase;

    public OrderQueryRpcRest(GetOrderUsecase getOrderUsecase, ListOrderRecordsUsecase listOrderRecordsUsecase) {
        this.getOrderUsecase = getOrderUsecase;
        this.listOrderRecordsUsecase = listOrderRecordsUsecase;
    }

    @Override
    public List<OrderRecordQueryView> findRecords(UUID orderId) {
        return listOrderRecordsUsecase.list(new ListOrderRecordsQuery(orderId)).stream()
                .map(entry -> new OrderRecordQueryView(entry.type().name(), entry.at(), entry.userId()))
                .toList();
    }
    /** 模組之間的查詢，不代表某個使用者。 */
    @Override
    public OrderQueryView get(UUID orderId) {
        return toView(getOrderUsecase.getOrder(new GetOrderQuery(orderId, AccessibleOwners.all())));
    }

    private static OrderQueryView toView(Order order) {
        var delivery = order.getDeliveryTerms();
        return new OrderQueryView(
                order.getId(),
                order.getOwnerId(),
                order.getExternalOrderNo(),
                delivery.facilityId(),
                delivery.deliveryMethod().name(),
                delivery.carrierId(),
                delivery.shipToZone(),
                delivery.shipToAddress(),
                delivery.promisedDeliveryDate(),
                delivery.dispatchBy(),
                delivery.releasePriority(),
                order.getStatus().name(),
                order.getReceivedAt(),
                order.getPlacedAt(),
                order.getAllocatedAt(),
                order.getCancelledAt(),
                order.getCancellationRequestId(),
                order.getCancellationReason(),
                order.getFulfilledAt(),
                order.getFulfilledByShipmentId(),
                order.getLines().stream()
                        .map(line -> new OrderLineQueryView(
                                line.getId(),
                                line.getLineNo(),
                                line.getSkuCode(),
                                line.getQuantity(),
                                line.getMinRemainingDays()))
                        .toList());
    }
}

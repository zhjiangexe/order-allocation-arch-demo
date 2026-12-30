package com.flowzati.archone.ordering.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.ordering.application.enums.OrderApplicationErrorCode;
import com.flowzati.archone.ordering.application.invocation.ListOrderRecordsQuery;
import com.flowzati.archone.ordering.application.result.OrderRecordView;
import com.flowzati.archone.ordering.application.store.OrderRecordStore;
import com.flowzati.archone.ordering.application.store.OrderStore;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 訂單本身的操作紀錄，依發生順序。 */
@Service
public class ListOrderRecordsUsecase {

    private final OrderStore orderStore;
    private final OrderRecordStore orderRecordStore;

    public ListOrderRecordsUsecase(OrderStore orderStore, OrderRecordStore orderRecordStore) {
        this.orderStore = orderStore;
        this.orderRecordStore = orderRecordStore;
    }

    @Transactional(readOnly = true)
    public List<OrderRecordView> list(ListOrderRecordsQuery query) {
        if (orderStore.findById(query.orderId()).isEmpty()) {
            throw new NotFoundException(
                    OrderApplicationErrorCode.ORDER_NOT_FOUND, "Order not found: " + query.orderId());
        }
        return orderRecordStore.findByOrderId(query.orderId());
    }
}

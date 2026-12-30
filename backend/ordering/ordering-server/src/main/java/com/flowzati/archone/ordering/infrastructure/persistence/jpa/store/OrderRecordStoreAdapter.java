package com.flowzati.archone.ordering.infrastructure.persistence.jpa.store;

import com.flowzati.archone.ordering.application.result.OrderRecordView;
import com.flowzati.archone.ordering.application.store.OrderRecordStore;
import com.flowzati.archone.ordering.domain.enums.OrderRecordType;
import com.flowzati.archone.ordering.domain.valueobject.OrderRecord;
import com.flowzati.archone.ordering.infrastructure.persistence.jpa.model.OrderRecordEntity;
import com.flowzati.archone.ordering.infrastructure.persistence.jpa.repository.JpaOrderRecordRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class OrderRecordStoreAdapter implements OrderRecordStore {

    private final JpaOrderRecordRepository repository;

    public OrderRecordStoreAdapter(JpaOrderRecordRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(OrderRecord orderRecord) {
        // 被拒絕的申請不會改變訂單，重送時沒有狀態可以判斷，因此先查這次申請是否已經記過。
        if (orderRecord.type() == OrderRecordType.CANCELLATION_REJECTED
                && repository.existsByOrderIdAndTypeAndCancellationRequestId(
                        orderRecord.orderId(), orderRecord.type(), orderRecord.cancellationRequestId())) {
            return;
        }
        repository.save(new OrderRecordEntity(
                orderRecord.orderId(), orderRecord.type(), orderRecord.cancellationRequestId(), orderRecord.userId()));
    }

    @Override
    public List<OrderRecordView> findByOrderId(UUID orderId) {
        return repository.findByOrderIdOrderByIdAsc(orderId).stream()
                .map(entity -> new OrderRecordView(entity.getType(), entity.getRecordedAt(), entity.getRecordedBy()))
                .toList();
    }
}

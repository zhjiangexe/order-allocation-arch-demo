package com.flowzati.archone.ordering.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.ordering.domain.enums.OrderRecordType;
import com.flowzati.archone.ordering.infrastructure.persistence.jpa.model.OrderRecordEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaOrderRecordRepository extends JpaRepository<OrderRecordEntity, Long> {

    List<OrderRecordEntity> findByOrderIdOrderByIdAsc(UUID orderId);

    boolean existsByOrderIdAndTypeAndCancellationRequestId(
            UUID orderId, OrderRecordType type, UUID cancellationRequestId);
}

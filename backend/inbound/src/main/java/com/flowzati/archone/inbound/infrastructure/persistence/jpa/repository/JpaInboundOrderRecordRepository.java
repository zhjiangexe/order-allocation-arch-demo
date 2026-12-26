package com.flowzati.archone.inbound.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.inbound.infrastructure.persistence.jpa.model.InboundOrderRecordEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaInboundOrderRecordRepository extends JpaRepository<InboundOrderRecordEntity, Long> {

    List<InboundOrderRecordEntity> findByInboundOrderIdOrderById(UUID inboundOrderId);
}

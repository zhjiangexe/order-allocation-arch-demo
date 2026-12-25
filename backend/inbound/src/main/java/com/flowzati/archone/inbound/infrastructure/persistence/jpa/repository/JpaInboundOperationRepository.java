package com.flowzati.archone.inbound.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.inbound.infrastructure.persistence.jpa.model.InboundOperationEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaInboundOperationRepository extends JpaRepository<InboundOperationEntity, UUID> {

    Optional<InboundOperationEntity> findByExternalReference(String externalReference);
}

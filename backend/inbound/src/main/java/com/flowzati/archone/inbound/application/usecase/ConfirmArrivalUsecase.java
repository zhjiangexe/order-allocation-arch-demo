package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.inbound.application.invocation.ConfirmArrivalCommand;
import com.flowzati.archone.inbound.application.store.InboundOperationStore;
import com.flowzati.archone.inbound.domain.aggregate.InboundOperation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConfirmArrivalUsecase {

    private static final Logger log = LoggerFactory.getLogger(ConfirmArrivalUsecase.class);

    private final InboundOperationStore repository;

    public ConfirmArrivalUsecase(InboundOperationStore repository) {
        this.repository = repository;
    }

    @Transactional
    public void handle(ConfirmArrivalCommand command) {
        InboundOperation operation = required(command.inboundOperationId());
        operation.confirmArrival(command.arrivedAt());
        repository.save(operation);
        log.info("Inbound arrival confirmed: inboundOperationId={}, status={}", operation.id(), operation.status());
    }

    private InboundOperation required(java.util.UUID operationId) {
        return repository
                .findById(operationId)
                .orElseThrow(() -> new IllegalStateException("Inbound operation not found: " + operationId));
    }
}

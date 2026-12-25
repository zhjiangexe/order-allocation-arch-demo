package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.inbound.application.invocation.RecordInspectionCommand;
import com.flowzati.archone.inbound.application.store.InboundOperationStore;
import com.flowzati.archone.inbound.domain.aggregate.InboundOperation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecordInspectionUsecase {

    private static final Logger log = LoggerFactory.getLogger(RecordInspectionUsecase.class);

    private final InboundOperationStore repository;

    public RecordInspectionUsecase(InboundOperationStore repository) {
        this.repository = repository;
    }

    @Transactional
    public void handle(RecordInspectionCommand command) {
        InboundOperation operation = required(command.inboundOperationId());
        operation.recordInspection(command.accepted(), command.reason(), command.inspectedAt());
        repository.save(operation);
        log.info(
                "Inbound inspection recorded: inboundOperationId={}, accepted={}, status={}",
                operation.id(),
                command.accepted(),
                operation.status());
    }

    private InboundOperation required(java.util.UUID operationId) {
        return repository
                .findById(operationId)
                .orElseThrow(() -> new IllegalStateException("Inbound operation not found: " + operationId));
    }
}

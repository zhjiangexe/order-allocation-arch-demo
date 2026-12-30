package com.flowzati.archone.fulfillment.infrastructure.configuration;

import com.flowzati.archone.fulfillment.application.port.CancellationRequestAcceptedPublisher;
import com.flowzati.archone.fulfillment.application.port.CancellationWorkflowPort;
import com.flowzati.archone.fulfillment.application.store.CancellationProcessStore;
import com.flowzati.archone.fulfillment.application.store.CancellationRecordStore;
import com.flowzati.archone.fulfillment.application.usecase.AcceptCancellationRequestUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RequestWorkflowCancellationUsecase;
import com.flowzati.archone.fulfillment.infrastructure.temporal.TemporalCancellationRequestAdapter;
import com.flowzati.archone.support.spring.orchestration.EnabledInEventsMode;
import com.flowzati.archone.support.spring.orchestration.EnabledInTemporalMode;
import io.temporal.client.WorkflowClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class CancellationUsecaseConfiguration {

    @Bean
    @EnabledInEventsMode
    AcceptCancellationRequestUsecase acceptCancellationRequestUsecase(
            CancellationRequestAcceptedPublisher publisher,
            CancellationProcessStore store,
            CancellationRecordStore recordStore) {
        return new AcceptCancellationRequestUsecase(publisher, store, recordStore);
    }

    @Bean
    @EnabledInTemporalMode
    CancellationWorkflowPort cancellationWorkflowPort(WorkflowClient workflowClient) {
        return new TemporalCancellationRequestAdapter(workflowClient);
    }

    @Bean
    @EnabledInTemporalMode
    RequestWorkflowCancellationUsecase requestWorkflowCancellationUsecase(
            CancellationWorkflowPort cancellationWorkflowPort, CancellationRecordStore recordStore) {
        return new RequestWorkflowCancellationUsecase(cancellationWorkflowPort, recordStore);
    }
}

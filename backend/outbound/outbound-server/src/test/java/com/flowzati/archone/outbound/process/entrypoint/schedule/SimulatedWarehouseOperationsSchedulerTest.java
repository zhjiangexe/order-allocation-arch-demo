package com.flowzati.archone.outbound.process.entrypoint.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.flowzati.archone.outbound.process.application.usecase.ProcessCancellingShipmentsInteractor;
import com.flowzati.archone.outbound.process.application.usecase.ProcessDueShipmentsInteractor;
import com.flowzati.archone.outbound.process.application.usecase.ProcessOpenPickingWorksInteractor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class SimulatedWarehouseOperationsSchedulerTest {

    @Test
    void usesTheSameSchedulerByDefaultButStillAllowsTestsToDisableIt() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(SimulatedWarehouseOperationsScheduler.class)
                .withBean(ProcessDueShipmentsInteractor.class, () -> mock(ProcessDueShipmentsInteractor.class))
                .withBean(ProcessOpenPickingWorksInteractor.class, () -> mock(ProcessOpenPickingWorksInteractor.class))
                .withBean(
                        ProcessCancellingShipmentsInteractor.class,
                        () -> mock(ProcessCancellingShipmentsInteractor.class));

        runner.run(context -> assertThat(context).hasSingleBean(SimulatedWarehouseOperationsScheduler.class));
        runner.withPropertyValues("archone.outbound.simulation.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(SimulatedWarehouseOperationsScheduler.class));
    }

    @Test
    void delegatesEachSchedulerTickToTheDurableBatchUsecase() {
        ProcessDueShipmentsInteractor usecase = mock(ProcessDueShipmentsInteractor.class);
        ProcessCancellingShipmentsInteractor cancellationUsecase = mock(ProcessCancellingShipmentsInteractor.class);

        ProcessOpenPickingWorksInteractor pickingUsecase = mock(ProcessOpenPickingWorksInteractor.class);
        new SimulatedWarehouseOperationsScheduler(usecase, pickingUsecase, cancellationUsecase)
                .simulateWarehouseOperations();

        verify(cancellationUsecase).execute();
        verify(pickingUsecase).execute();
        verify(usecase).execute();
    }
}

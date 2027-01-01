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
    void runsOnlyWhenTheSimulationIsSwitchedOn() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(SimulatedWarehouseOperationsScheduler.class)
                .withBean(ProcessDueShipmentsInteractor.class, () -> mock(ProcessDueShipmentsInteractor.class))
                .withBean(ProcessOpenPickingWorksInteractor.class, () -> mock(ProcessOpenPickingWorksInteractor.class))
                .withBean(
                        ProcessCancellingShipmentsInteractor.class,
                        () -> mock(ProcessCancellingShipmentsInteractor.class));

        runner.run(context -> assertThat(context).doesNotHaveBean(SimulatedWarehouseOperationsScheduler.class));
        runner.withPropertyValues("archone.outbound.simulation.enabled=true")
                .run(context -> assertThat(context).hasSingleBean(SimulatedWarehouseOperationsScheduler.class));
    }

    @Test
    void delegatesEachSchedulerTickToTheDurableBatchUsecase() {
        ProcessDueShipmentsInteractor usecase = mock(ProcessDueShipmentsInteractor.class);

        ProcessOpenPickingWorksInteractor pickingUsecase = mock(ProcessOpenPickingWorksInteractor.class);
        ProcessCancellingShipmentsInteractor putbackUsecase = mock(ProcessCancellingShipmentsInteractor.class);
        new SimulatedWarehouseOperationsScheduler(usecase, pickingUsecase, putbackUsecase)
                .simulateWarehouseOperations();

        verify(pickingUsecase).execute();
        verify(putbackUsecase).execute();
        verify(usecase).execute();
    }
}

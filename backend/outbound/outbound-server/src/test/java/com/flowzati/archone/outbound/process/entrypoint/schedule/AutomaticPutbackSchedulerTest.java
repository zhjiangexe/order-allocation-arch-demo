package com.flowzati.archone.outbound.process.entrypoint.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.flowzati.archone.outbound.process.application.usecase.ProcessCancellingShipmentsInteractor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class AutomaticPutbackSchedulerTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(AutomaticPutbackScheduler.class)
            .withBean(
                    ProcessCancellingShipmentsInteractor.class, () -> mock(ProcessCancellingShipmentsInteractor.class));

    @Test
    void runsByDefaultEvenWhenTheWarehouseSimulationIsOff() {
        runner.run(context -> assertThat(context).hasSingleBean(AutomaticPutbackScheduler.class));
        runner.withPropertyValues("archone.outbound.simulation.enabled=false")
                .run(context -> assertThat(context).hasSingleBean(AutomaticPutbackScheduler.class));
    }

    @Test
    void canBeSwitchedOffOnItsOwn() {
        runner.withPropertyValues("archone.outbound.automatic-putback.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(AutomaticPutbackScheduler.class));
    }

    @Test
    void completesAcceptedCancellationsOnEachTick() {
        ProcessCancellingShipmentsInteractor interactor = mock(ProcessCancellingShipmentsInteractor.class);

        new AutomaticPutbackScheduler(interactor).putBackCancelledShipments();

        verify(interactor).execute();
    }
}

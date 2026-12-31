package com.flowzati.archone.bootstrap.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.flowzati.archone.outbound.process.application.usecase.ProcessCancellingShipmentsInteractor;
import com.flowzati.archone.outbound.process.application.usecase.ProcessDueShipmentsInteractor;
import com.flowzati.archone.outbound.process.application.usecase.ProcessOpenPickingWorksInteractor;
import com.flowzati.archone.outbound.process.entrypoint.schedule.AutomaticPutbackScheduler;
import com.flowzati.archone.outbound.process.entrypoint.schedule.SimulatedWarehouseOperationsScheduler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** 設定鍵與程式讀取的名稱不一致時不會報錯，只會用回預設值；這裡用實際的 application.properties 確認開關有效。 */
@DisplayName("模擬倉庫作業的開關")
class WarehouseSimulationSwitchTest {

    private final ApplicationContextRunner application = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withBean(ProcessDueShipmentsInteractor.class, () -> mock(ProcessDueShipmentsInteractor.class))
            .withBean(ProcessOpenPickingWorksInteractor.class, () -> mock(ProcessOpenPickingWorksInteractor.class))
            .withBean(
                    ProcessCancellingShipmentsInteractor.class, () -> mock(ProcessCancellingShipmentsInteractor.class))
            .withUserConfiguration(SimulatedWarehouseOperationsScheduler.class, AutomaticPutbackScheduler.class);

    @Test
    @DisplayName("沒有設定環境變數時會啟動")
    void runsByDefault() {
        application.run(context -> assertThat(context).hasSingleBean(SimulatedWarehouseOperationsScheduler.class));
    }

    @Test
    @DisplayName("環境變數設為 false 時不啟動")
    void staysOffWhenTheEnvironmentVariableIsFalse() {
        application
                .withPropertyValues("ORDER_PROMISING_WMS_SIMULATION_ENABLED=false")
                .run(context -> assertThat(context).doesNotHaveBean(SimulatedWarehouseOperationsScheduler.class));
    }

    @Test
    @DisplayName("關閉模擬時，取消後的放回仍然由系統完成")
    void keepsPuttingBackCancelledShipmentsWhenTheSimulationIsOff() {
        application
                .withPropertyValues("ORDER_PROMISING_WMS_SIMULATION_ENABLED=false")
                .run(context -> assertThat(context).hasSingleBean(AutomaticPutbackScheduler.class));
    }

    @Test
    @DisplayName("取消後的放回有自己的環境變數可以關閉")
    void stopsPuttingBackWhenItsOwnEnvironmentVariableIsFalse() {
        application
                .withPropertyValues("ORDER_PROMISING_AUTOMATIC_PUTBACK_ENABLED=false")
                .run(context -> assertThat(context)
                        .doesNotHaveBean(AutomaticPutbackScheduler.class)
                        .hasSingleBean(SimulatedWarehouseOperationsScheduler.class));
    }
}

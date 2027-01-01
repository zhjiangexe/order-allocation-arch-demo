package com.flowzati.archone.outbound.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.outbound.infrastructure.configuration.OutboundApplicationConfiguration;
import com.flowzati.archone.outbound.loading.application.usecase.ChangeOutboundLoadUsecase;
import com.flowzati.archone.outbound.loading.application.usecase.CreateDockDoorUsecase;
import com.flowzati.archone.outbound.loading.application.usecase.OpenOutboundLoadUsecase;
import com.flowzati.archone.outbound.loading.application.usecase.UpdateDockDoorUsecase;
import com.flowzati.archone.outbound.loading.infrastructure.persistence.jpa.repository.JpaDockDoorRepository;
import com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.repository.JpaCartonRepository;
import com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.repository.JpaPackingWorkRepository;
import com.flowzati.archone.outbound.picking.application.usecase.ConfirmPickUsecase;
import com.flowzati.archone.outbound.picking.infrastructure.persistence.jpa.repository.JpaPickingWorkRepository;
import com.flowzati.archone.outbound.process.application.usecase.AddShipmentsToLoadUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CancelLoadUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ChangeCartonShippingDetailsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CloseLoadingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CompletePackingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ConfirmGoodsFoundUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CreatePickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.GetHandoverManifestUsecase;
import com.flowzati.archone.outbound.process.application.usecase.HandOverLoadUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ListPutbackWorksUsecase;
import com.flowzati.archone.outbound.process.application.usecase.LoadCartonUsecase;
import com.flowzati.archone.outbound.process.application.usecase.PackCartonsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ProcessCancellingShipmentsInteractor;
import com.flowzati.archone.outbound.process.application.usecase.ProcessDueShipmentsInteractor;
import com.flowzati.archone.outbound.process.application.usecase.ProcessOpenPickingWorksInteractor;
import com.flowzati.archone.outbound.process.application.usecase.PutBackGoodsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.RemoveCartonsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.RemoveShipmentFromLoadUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ReportUnreturnedGoodsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.SimulatePickingToHandoverUsecase;
import com.flowzati.archone.outbound.process.application.usecase.SimulatePutbackUsecase;
import com.flowzati.archone.outbound.process.application.usecase.SimulateWaveReleaseUsecase;
import com.flowzati.archone.outbound.process.application.usecase.StageCartonUsecase;
import com.flowzati.archone.outbound.process.application.usecase.StartPackingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.UnreleaseShipmentUsecase;
import com.flowzati.archone.outbound.settings.application.usecase.UpdateOutboundSettingsUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.CancelShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.CompleteShipmentCancellationUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.ExpediteShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.GetOrderShipmentsUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.HandOverShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.HoldShipmentForStockUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.ListReleaseQueueUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.StageShipmentUsecase;
import com.flowzati.archone.outbound.shipment.infrastructure.persistence.jpa.repository.JpaShipmentRepository;
import com.flowzati.archone.outbound.wave.application.usecase.ReleaseWaveUsecase;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.simple.JdbcClient;

class OutboundApplicationConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(context ->
                    context.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance()))
            .withUserConfiguration(OutboundApplicationConfiguration.class)
            .withBean(JpaShipmentRepository.class, () -> mock(JpaShipmentRepository.class))
            .withBean(JdbcClient.class, () -> mock(JdbcClient.class))
            .withBean(JpaPickingWorkRepository.class, () -> mock(JpaPickingWorkRepository.class))
            .withBean(JpaPackingWorkRepository.class, () -> mock(JpaPackingWorkRepository.class))
            .withBean(JpaCartonRepository.class, () -> mock(JpaCartonRepository.class))
            .withBean(JpaDockDoorRepository.class, () -> mock(JpaDockDoorRepository.class))
            .withBean(IntegrationEventPublisher.class, () -> mock(IntegrationEventPublisher.class))
            .withBean(IntegrationEventDispatcherFactory.class, () -> mock(IntegrationEventDispatcherFactory.class))
            .withBean(BusinessClock.class, () -> mock(BusinessClock.class))
            .withBean(CurrentUserAccess.class, () -> mock(CurrentUserAccess.class));

    @Test
    void exposesEveryOutboundUsecaseAsASpringBean() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(CreateShipmentUsecase.class);
            assertThat(context).hasSingleBean(CancelShipmentUsecase.class);
            assertThat(context).hasSingleBean(CompleteShipmentCancellationUsecase.class);
            assertThat(context).hasSingleBean(GetOrderShipmentsUsecase.class);
            assertThat(context).hasSingleBean(ReleaseWaveUsecase.class);
            assertThat(context).hasSingleBean(UnreleaseShipmentUsecase.class);
            assertThat(context).hasSingleBean(ExpediteShipmentUsecase.class);
            assertThat(context).hasSingleBean(ListReleaseQueueUsecase.class);
            assertThat(context).hasSingleBean(ConfirmPickUsecase.class);
            assertThat(context).hasSingleBean(StartPackingUsecase.class);
            assertThat(context).hasSingleBean(PackCartonsUsecase.class);
            assertThat(context).hasSingleBean(ChangeCartonShippingDetailsUsecase.class);
            assertThat(context).hasSingleBean(RemoveCartonsUsecase.class);
            assertThat(context).hasSingleBean(CompletePackingUsecase.class);
            assertThat(context).hasSingleBean(StageShipmentUsecase.class);
            assertThat(context).hasSingleBean(HandOverShipmentUsecase.class);
            assertThat(context).hasSingleBean(CreateDockDoorUsecase.class);
            assertThat(context).hasSingleBean(UpdateDockDoorUsecase.class);
            assertThat(context).hasSingleBean(UpdateOutboundSettingsUsecase.class);
            assertThat(context).hasSingleBean(OpenOutboundLoadUsecase.class);
            assertThat(context).hasSingleBean(ChangeOutboundLoadUsecase.class);
            assertThat(context).hasSingleBean(AddShipmentsToLoadUsecase.class);
            assertThat(context).hasSingleBean(RemoveShipmentFromLoadUsecase.class);
            assertThat(context).hasSingleBean(StageCartonUsecase.class);
            assertThat(context).hasSingleBean(LoadCartonUsecase.class);
            assertThat(context).hasSingleBean(CloseLoadingUsecase.class);
            assertThat(context).hasSingleBean(HandOverLoadUsecase.class);
            assertThat(context).hasSingleBean(CancelLoadUsecase.class);
            assertThat(context).hasSingleBean(GetHandoverManifestUsecase.class);
            assertThat(context).hasSingleBean(HoldShipmentForStockUsecase.class);
            assertThat(context).hasSingleBean(CreatePickingWorkUsecase.class);
            assertThat(context).hasSingleBean(SimulateWaveReleaseUsecase.class);
            assertThat(context).hasSingleBean(SimulatePickingToHandoverUsecase.class);
            assertThat(context).hasSingleBean(ProcessOpenPickingWorksInteractor.class);
            assertThat(context).hasSingleBean(ProcessDueShipmentsInteractor.class);
            assertThat(context).hasSingleBean(ListPutbackWorksUsecase.class);
            assertThat(context).hasSingleBean(ConfirmGoodsFoundUsecase.class);
            assertThat(context).hasSingleBean(PutBackGoodsUsecase.class);
            assertThat(context).hasSingleBean(ReportUnreturnedGoodsUsecase.class);
            assertThat(context).hasSingleBean(SimulatePutbackUsecase.class);
            assertThat(context).hasSingleBean(ProcessCancellingShipmentsInteractor.class);
        });
    }
}

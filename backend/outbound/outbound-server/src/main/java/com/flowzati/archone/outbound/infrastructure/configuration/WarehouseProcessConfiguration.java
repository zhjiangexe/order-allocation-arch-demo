package com.flowzati.archone.outbound.infrastructure.configuration;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.process.application.usecase.ProcessCancellingShipmentsInteractor;
import com.flowzati.archone.outbound.process.application.usecase.ProcessDueShipmentsInteractor;
import com.flowzati.archone.outbound.process.application.usecase.SimulateWarehouseOperationsUsecase;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CompleteShipmentCancellationUsecase;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires warehouse background processes whose construction depends on runtime settings. */
@Configuration(proxyBeanMethods = false)
public class WarehouseProcessConfiguration {

    @Bean
    ProcessDueShipmentsInteractor processDueShipmentsInteractor(
            ShipmentStore shipmentStore,
            SimulateWarehouseOperationsUsecase simulateWarehouseOperationsUsecase,
            BusinessClock appClock,
            @Value("${archone.outbound.simulation.processing-delay:10s}") Duration processingDelay,
            @Value("${archone.outbound.simulation.batch-limit:100}") int batchLimit) {
        return new ProcessDueShipmentsInteractor(
                shipmentStore, simulateWarehouseOperationsUsecase, appClock, processingDelay, batchLimit);
    }

    @Bean
    ProcessCancellingShipmentsInteractor processCancellingShipmentsInteractor(
            ShipmentStore shipmentStore,
            CompleteShipmentCancellationUsecase completeShipmentCancellationUsecase,
            BusinessClock appClock,
            @Value("${archone.outbound.simulation.cancellation-batch-limit:100}") int batchLimit) {
        return new ProcessCancellingShipmentsInteractor(
                shipmentStore, completeShipmentCancellationUsecase, appClock, batchLimit);
    }
}

package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import com.flowzati.archone.outbound.process.application.invocation.CreatePickingWorkCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentLine;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 儲位決定後，為已放行的出貨單建立揀貨工作。 */
@Service
public class CreatePickingWorkUsecase {

    private static final Logger log = LoggerFactory.getLogger(CreatePickingWorkUsecase.class);

    private final ShipmentStore shipmentStore;
    private final PickingWorkStore pickingWorkStore;

    public CreatePickingWorkUsecase(ShipmentStore shipmentStore, PickingWorkStore pickingWorkStore) {
        this.shipmentStore = shipmentStore;
        this.pickingWorkStore = pickingWorkStore;
    }

    /** 可重送：已有揀貨工作、出貨單已不在等待揀貨，或這份結果屬於已收回的那一次放行時，不做任何事。 */
    @Transactional
    public void execute(CreatePickingWorkCommand command) {
        Shipment shipment = shipmentStore
                .claimByStockOperationId(command.stockOperationId())
                .orElseThrow(() -> new IllegalStateException(
                        "Shipment not found for stock operation: " + command.stockOperationId()));
        if (shipment.status() != ShipmentStatus.RELEASED
                || (command.waveId() != null && !command.waveId().equals(shipment.waveId()))
                || pickingWorkStore.findByShipmentId(shipment.id()).isPresent()) {
            log.info("Picking work not created: shipmentId={}, status={}", shipment.id(), shipment.status());
            return;
        }
        requireSameQuantities(shipment, command);
        pickingWorkStore.save(new PickingWork(
                IdGenerator.nextId(),
                shipment.id(),
                command.picks().stream()
                        .map(pick -> new PickTask(
                                IdGenerator.nextId(),
                                pick.orderLineId(),
                                pick.moveId(),
                                pick.skuCode(),
                                pick.locationId(),
                                pick.quantity(),
                                pick.expiryDate(),
                                pick.mixedExpiry()))
                        .toList()));
    }

    private static void requireSameQuantities(Shipment shipment, CreatePickingWorkCommand command) {
        Map<UUID, Integer> planned =
                shipment.lines().stream().collect(Collectors.toMap(ShipmentLine::moveId, ShipmentLine::quantity));
        Map<UUID, Integer> picked = command.picks().stream()
                .collect(Collectors.groupingBy(
                        CreatePickingWorkCommand.Pick::moveId,
                        Collectors.summingInt(CreatePickingWorkCommand.Pick::quantity)));
        if (!planned.equals(picked)) {
            throw new IllegalStateException("Assigned picks do not cover the shipment: " + shipment.id());
        }
    }
}

package com.flowzati.archone.outbound.shipment.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.outbound.shipment.application.enums.ShipmentApplicationErrorCode;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.MovementLine;
import com.flowzati.archone.outbound.shipment.application.result.CreateShipmentResult;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentOrderSource;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentOrderSourceStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipTo;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentLine;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 庫存保留後建立出貨單；因貨不夠而等待的出貨單，重新保留後也由這裡回到待放行。 */
@Service
public class CreateShipmentUsecase {

    private final ShipmentStore shipmentStore;
    private final ShipmentRecordStore shipmentRecordStore;
    private final ShipmentOrderSourceStore shipmentOrderSourceStore;

    public CreateShipmentUsecase(
            ShipmentStore shipmentStore,
            ShipmentRecordStore shipmentRecordStore,
            ShipmentOrderSourceStore shipmentOrderSourceStore) {
        this.shipmentStore = shipmentStore;
        this.shipmentRecordStore = shipmentRecordStore;
        this.shipmentOrderSourceStore = shipmentOrderSourceStore;
    }

    /**
     * 建立或依 stock operation ID 冪等讀回 Shipment，並只回傳 application-layer result。
     * 呼叫端若需要後續操作 aggregate，應透過對應 use case，而不是持有這裡回傳的 domain object。
     */
    @Transactional
    public CreateShipmentResult handle(CreateShipmentCommand command) {
        Shipment shipment = shipmentStore
                .findByStockOperationId(command.stockOperationId())
                .map(existing -> resume(requireSameSnapshot(existing, command)))
                .orElseGet(() -> create(command));
        return new CreateShipmentResult(shipment.id());
    }

    private Shipment resume(Shipment existing) {
        if (existing.resumeAfterStockReserved()) {
            shipmentStore.save(existing);
        }
        return existing;
    }

    private Shipment requireSameSnapshot(Shipment existing, CreateShipmentCommand command) {
        Set<MovementLine> existingLines = existing.lines().stream()
                .map(line -> new MovementLine(line.orderLineId(), line.moveId(), line.skuCode(), line.quantity()))
                .collect(Collectors.toSet());
        boolean same = existing.orderId().equals(command.orderId())
                && existing.ownerId().equals(command.ownerId())
                && existing.facilityId().equals(command.facilityId())
                && existingLines.equals(Set.copyOf(command.lines()))
                && existing.dispatchBy().equals(command.dispatchBy())
                && existing.releasePriority() == command.releasePriority();
        if (!same) {
            throw new ApplicationConflictException(
                    ShipmentApplicationErrorCode.STOCK_OPERATION_SNAPSHOT_CONFLICT,
                    "Stock operation was already handed off with a different snapshot: " + command.stockOperationId());
        }
        return existing;
    }

    private Shipment create(CreateShipmentCommand command) {
        ShipmentOrderSource order = shipmentOrderSourceStore
                .findByOrderId(command.orderId())
                .orElseThrow(() -> new IllegalStateException("Order not found for Shipment: " + command.orderId()));

        Shipment shipment = Shipment.create(
                command.shipmentId(),
                command.stockOperationId(),
                command.orderId(),
                order.externalOrderNo(),
                order.deliveryMethod(),
                order.carrierId(),
                new ShipTo(order.shipToZone(), order.shipToAddress()),
                command.ownerId(),
                command.facilityId(),
                shipmentLines(command, order.minRemainingDays()),
                command.dispatchBy(),
                command.releasePriority(),
                command.createdAt());
        shipmentStore.save(shipment);
        shipmentRecordStore.save(ShipmentRecord.of(shipment.id(), ShipmentRecordType.CREATED));
        return shipment;
    }

    private static List<ShipmentLine> shipmentLines(
            CreateShipmentCommand command, Map<UUID, Integer> minRemainingDays) {
        return command.lines().stream()
                .map(line -> new ShipmentLine(
                        line.orderLineId(),
                        line.moveId(),
                        line.skuCode(),
                        line.quantity(),
                        minRemainingDays.get(line.orderLineId())))
                .toList();
    }
}

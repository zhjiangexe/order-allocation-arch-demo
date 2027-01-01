package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.ApplicationRuleViolationException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.picking.application.event.PickShortageReported;
import com.flowzati.archone.outbound.picking.application.invocation.ConfirmPickCommand;
import com.flowzati.archone.outbound.picking.application.port.PickShortageReportedPublisher;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.application.usecase.ConfirmPickUsecase;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import com.flowzati.archone.outbound.picking.domain.enums.PickTaskStatus;
import com.flowzati.archone.outbound.process.application.enums.PickingProcessErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.ConfirmScannedPickCommand;
import com.flowzati.archone.outbound.process.application.result.PickingWorkView;
import com.flowzati.archone.outbound.process.application.service.PickingWorkViewService;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 人員確認一筆揀貨：出貨單已申請取消就攔下。拿到的比較少時照實記下，並請庫存找別格的貨。
 *
 * <p>已經確認過的任務重送時不再檢查，直接回傳目前的工作。
 */
@Service
public class ConfirmScannedPickUsecase {

    private final PickingWorkStore pickingWorkStore;
    private final ShipmentStore shipmentStore;
    private final ConfirmPickUsecase confirmPickUsecase;
    private final PickingWorkViewService pickingWorkViewService;
    private final ShipmentRecordStore shipmentRecordStore;
    private final PickShortageReportedPublisher pickShortageReportedPublisher;

    public ConfirmScannedPickUsecase(
            PickingWorkStore pickingWorkStore,
            ShipmentStore shipmentStore,
            ConfirmPickUsecase confirmPickUsecase,
            PickingWorkViewService pickingWorkViewService,
            ShipmentRecordStore shipmentRecordStore,
            PickShortageReportedPublisher pickShortageReportedPublisher) {
        this.pickingWorkStore = pickingWorkStore;
        this.shipmentStore = shipmentStore;
        this.confirmPickUsecase = confirmPickUsecase;
        this.pickingWorkViewService = pickingWorkViewService;
        this.shipmentRecordStore = shipmentRecordStore;
        this.pickShortageReportedPublisher = pickShortageReportedPublisher;
    }

    @Transactional
    public PickingWorkView handle(ConfirmScannedPickCommand command) {
        PickingWork work = pickingWorkStore
                .findByPickTaskId(command.pickTaskId())
                .orElseThrow(() -> new NotFoundException(
                        PickingProcessErrorCode.PICK_TASK_NOT_FOUND, "Pick task not found: " + command.pickTaskId()));
        Shipment shipment = shipmentStore
                .findById(work.shipmentId())
                .orElseThrow(() -> new IllegalStateException("Shipment not found: " + work.shipmentId()));
        command.owners().requireAccess(shipment.ownerId());
        PickTask task = work.pickTasks().stream()
                .filter(candidate -> candidate.id().equals(command.pickTaskId()))
                .findFirst()
                .orElseThrow();
        boolean firstConfirmation = task.status() == PickTaskStatus.PENDING;
        // 取消完成後還沒揀的任務會變成已取消；對揀貨的人來說原因一樣是訂單取消了。
        if (task.status() == PickTaskStatus.PENDING || task.status() == PickTaskStatus.CANCELLED) {
            if (shipment.isStoppedByCancellation()) {
                throw new ApplicationConflictException(
                        PickingProcessErrorCode.STOPPED_BY_CANCELLATION,
                        "Shipment cancellation was requested; picking stopped: " + shipment.id());
            }
            if (command.quantity() > task.requestedQuantity()) {
                throw new ApplicationRuleViolationException(
                        PickingProcessErrorCode.QUANTITY_MISMATCH,
                        "Picked quantity must not exceed the requested quantity: " + task.id());
            }
        }
        confirmPickUsecase.handle(new ConfirmPickCommand(
                command.pickTaskId(),
                command.pickedBy(),
                command.scannedLocationId(),
                command.scannedSkuCode(),
                command.quantity(),
                command.expiryConfirmed(),
                command.confirmedExpiryDate(),
                command.unscannableReason(),
                command.shortageReason(),
                command.confirmedAt()));
        if (firstConfirmation && command.shortageReason() != null) {
            reportShortage(shipment, task, command);
        }
        return pickingWorkViewService.view(work.id());
    }

    private void reportShortage(Shipment shipment, PickTask task, ConfirmScannedPickCommand command) {
        shipmentRecordStore.save(ShipmentRecord.by(
                shipment.id(),
                switch (command.shortageReason()) {
                    case NOT_FOUND -> ShipmentRecordType.PICK_NOT_FOUND;
                    case DAMAGED -> ShipmentRecordType.PICK_DAMAGED;
                },
                command.pickedBy()));
        pickShortageReportedPublisher.publish(new PickShortageReported(
                task.id(),
                shipment.id(),
                shipment.stockOperationId(),
                shipment.orderId(),
                task.moveId(),
                task.sourceLocationId(),
                task.expiryDate(),
                task.requestedQuantity() - command.quantity(),
                command.shortageReason(),
                command.confirmedAt(),
                command.pickedBy()));
    }
}

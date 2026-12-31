package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.dispatch.application.store.ShipmentDispatchStore;
import com.flowzati.archone.outbound.packing.application.store.CartonRecordStore;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.application.store.PackingWorkStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.process.application.invocation.CloseCancelledShipmentWorkCommand;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 出貨單完成取消後，收掉它的揀貨工作、包裝工作、箱子與出庫作業。 */
@Service
public class CloseCancelledShipmentWorkUsecase {

    private final PickingWorkStore pickingWorkStore;
    private final ShipmentDispatchStore shipmentDispatchStore;
    private final PackingWorkStore packingWorkStore;
    private final CartonStore cartonStore;
    private final CartonRecordStore cartonRecordStore;

    public CloseCancelledShipmentWorkUsecase(
            PickingWorkStore pickingWorkStore,
            ShipmentDispatchStore shipmentDispatchStore,
            PackingWorkStore packingWorkStore,
            CartonStore cartonStore,
            CartonRecordStore cartonRecordStore) {
        this.pickingWorkStore = pickingWorkStore;
        this.shipmentDispatchStore = shipmentDispatchStore;
        this.packingWorkStore = packingWorkStore;
        this.cartonStore = cartonStore;
        this.cartonRecordStore = cartonRecordStore;
    }

    /** 必須在發布事件的那個交易裡執行：兩邊一起成功或一起 rollback，不會留下半套狀態。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void execute(CloseCancelledShipmentWorkCommand command) {
        pickingWorkStore.findByShipmentId(command.shipmentId()).ifPresent(work -> {
            work.completeCancellationRecovery();
            pickingWorkStore.save(work);
        });
        // 已經交給物流商的出貨單不能取消，由這一步拒絕；所以排在作廢箱子之前。
        shipmentDispatchStore.findByShipmentId(command.shipmentId()).ifPresent(shipmentDispatch -> {
            if (shipmentDispatch.cancel()) {
                shipmentDispatchStore.save(shipmentDispatch);
            }
        });
        packingWorkStore.lockByShipmentId(command.shipmentId()).ifPresent(work -> {
            if (work.cancel()) {
                packingWorkStore.save(work);
            }
            List<Carton> cancelled = cartonStore.findByShipmentId(command.shipmentId()).stream()
                    .filter(Carton::cancel)
                    .toList();
            cartonStore.saveAll(cancelled);
            cartonRecordStore.saveAll(
                    cancelled.stream().map(Carton::cancelledRecord).toList());
        });
    }
}

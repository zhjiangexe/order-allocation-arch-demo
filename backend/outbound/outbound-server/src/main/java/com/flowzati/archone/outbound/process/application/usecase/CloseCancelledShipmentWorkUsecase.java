package com.flowzati.archone.outbound.process.application.usecase;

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

/** 出貨單完成取消後，收掉它的揀貨工作、包裝工作與箱子。 */
@Service
public class CloseCancelledShipmentWorkUsecase {

    private final PickingWorkStore pickingWorkStore;
    private final PackingWorkStore packingWorkStore;
    private final CartonStore cartonStore;
    private final CartonRecordStore cartonRecordStore;

    public CloseCancelledShipmentWorkUsecase(
            PickingWorkStore pickingWorkStore,
            PackingWorkStore packingWorkStore,
            CartonStore cartonStore,
            CartonRecordStore cartonRecordStore) {
        this.pickingWorkStore = pickingWorkStore;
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

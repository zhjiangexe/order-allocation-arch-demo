package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.process.application.invocation.AcceptShortDatedGoodsCommand;
import com.flowzati.archone.outbound.process.application.invocation.AcceptShortDatedGoodsCommand.Batch;
import com.flowzati.archone.outbound.process.application.result.ShortDatedGoods;
import com.flowzati.archone.outbound.process.application.service.PackingService;
import com.flowzati.archone.outbound.process.application.store.ShortDatedGoodsStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 貨主同意照出不夠新鮮的貨。過期的貨不在內，同意也不能出。 */
@Service
public class AcceptShortDatedGoodsUsecase {

    private final PackingService packingService;
    private final ShortDatedGoodsStore shortDatedGoodsStore;
    private final ShipmentRecordStore shipmentRecordStore;
    private final BusinessClock clock;

    public AcceptShortDatedGoodsUsecase(
            PackingService packingService,
            ShortDatedGoodsStore shortDatedGoodsStore,
            ShipmentRecordStore shipmentRecordStore,
            BusinessClock clock) {
        this.packingService = packingService;
        this.shortDatedGoodsStore = shortDatedGoodsStore;
        this.shipmentRecordStore = shipmentRecordStore;
        this.clock = clock;
    }

    /** @return 是否由這次呼叫同意；已經同意過，或這張單已出貨、已取消時為 {@code false}，不會多一筆紀錄 */
    @Transactional
    public boolean execute(AcceptShortDatedGoodsCommand command) {
        Shipment shipment = packingService.requireShipment(command.shipmentId(), command.owners());
        List<ShortDatedGoods> accepted = shortDatedGoodsStore.findAwaitingOwner(shipment.id(), clock.today()).stream()
                .filter(goods -> command.batches().contains(new Batch(goods.skuCode(), goods.expiryDate())))
                .toList();
        if (accepted.isEmpty()) {
            return false;
        }
        shortDatedGoodsStore.saveAcceptance(shipment.id(), accepted, command.userId(), command.acceptedAt());
        shipmentRecordStore.save(ShipmentRecord.withReason(
                shipment.id(), ShipmentRecordType.SHORT_DATED_ACCEPTED, command.userId(), command.reason()));
        return true;
    }
}

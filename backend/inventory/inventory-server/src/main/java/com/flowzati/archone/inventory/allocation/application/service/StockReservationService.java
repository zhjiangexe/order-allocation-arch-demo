package com.flowzati.archone.inventory.allocation.application.service;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.allocation.application.event.StockReserved;
import com.flowzati.archone.inventory.allocation.application.port.StockReservedPublisher;
import com.flowzati.archone.inventory.allocation.domain.valueobject.SkuQuantities;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockMoveDemand;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockOperationDemand;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationStore;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperation;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
import com.flowzati.archone.inventory.movement.domain.valueobject.CommittableStock;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 整張單的數量都夠才保留；只答應數量，不決定儲位。在呼叫端 Usecase 的交易內執行。 */
@Component
public class StockReservationService {

    private final StockOperationStore stockOperationStore;
    private final StockMoveStore stockMoveStore;
    private final CommittableStockStore committableStockStore;
    private final StockOperationRecordStore stockOperationRecordStore;
    private final StockReservedPublisher stockReservedPublisher;
    private final BusinessClock clock;

    public StockReservationService(
            StockOperationStore stockOperationStore,
            StockMoveStore stockMoveStore,
            CommittableStockStore committableStockStore,
            StockOperationRecordStore stockOperationRecordStore,
            StockReservedPublisher stockReservedPublisher,
            BusinessClock clock) {
        this.stockOperationStore = stockOperationStore;
        this.stockMoveStore = stockMoveStore;
        this.committableStockStore = committableStockStore;
        this.stockOperationRecordStore = stockOperationRecordStore;
        this.stockReservedPublisher = stockReservedPublisher;
        this.clock = clock;
    }

    /**
     * @param expiryLimits 排在前面、還在等貨的單要求比較新鮮的商品：這張單只能拿效期早於這一天的貨
     * @return 還缺的數量；全部足夠並已保留時為空。這張單已不在等待時什麼都不做，也回傳空。
     */
    public SkuQuantities reserve(StockOperationDemand demand, Map<String, LocalDate> expiryLimits) {
        StockOperation operation = stockOperationStore
                .lockById(demand.stockOperationId())
                .orElseThrow(() ->
                        new IllegalStateException("Stock operation no longer exists: " + demand.stockOperationId()));
        if (operation.state() != StockOperationState.CONFIRMED) {
            return SkuQuantities.empty();
        }
        List<StockMove> moves = stockMoveStore.lockByStockOperationIdInIdOrder(operation.id());
        SkuQuantities missing = missing(demand, expiryLimits);
        if (!missing.isEmpty()) {
            return missing;
        }
        moves.forEach(StockMove::reserve);
        stockMoveStore.saveAll(moves);
        operation.reserve();
        stockOperationStore.save(operation);
        stockOperationRecordStore.save(StockOperationRecord.of(operation.id(), StockOperationRecordType.RESERVED));
        stockReservedPublisher.publish(new StockReserved(
                operation.id(),
                demand.facilityId(),
                operation.source(),
                operation.ownerId(),
                operation.dispatchBy(),
                operation.releasePriority(),
                clock.instant(),
                moves.stream()
                        .sorted(Comparator.comparingInt(StockMove::getLineSequence))
                        .map(move -> new StockReserved.Move(
                                move.getId(), move.getSourceLineId(), move.getSkuCode(), move.getDemandQuantity()))
                        .toList()));
        return SkuQuantities.empty();
    }

    /** 要求最新鮮的先算：它能拿的貨最少，其他行再從剩下的裡面拿。 */
    private SkuQuantities missing(StockOperationDemand demand, Map<String, LocalDate> expiryLimits) {
        Map<String, CommittableStock> stocks = new HashMap<>(committableStockStore.lockAndFind(
                demand.ownerId(), demand.facilityId(), demand.skuCodes(), clock.today()));
        expiryLimits.forEach(
                (skuCode, limit) -> stocks.computeIfPresent(skuCode, (sku, stock) -> stock.olderThan(limit)));
        Map<String, Integer> missing = new LinkedHashMap<>();
        demand.moves().stream()
                .sorted(Comparator.comparing(StockMoveDemand::earliestExpiry).reversed())
                .forEach(move -> {
                    CommittableStock stock = stocks.get(move.skuCode());
                    int shortage =
                            move.quantity() - Math.clamp(stock.quantityFor(move.earliestExpiry()), 0, move.quantity());
                    if (shortage > 0) {
                        missing.merge(move.skuCode(), shortage, Math::addExact);
                    }
                    stocks.put(move.skuCode(), stock.withPromised(move.earliestExpiry(), move.quantity() - shortage));
                });
        return SkuQuantities.of(missing);
    }
}

package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.balance.application.event.StockAvailabilityIncreased;
import com.flowzati.archone.inventory.balance.application.port.StockAvailabilityIncreasedPublisher;
import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.application.store.StockRecordStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockIncrease;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecord;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecordChange;
import com.flowzati.archone.inventory.location.application.store.StockLocationStore;
import com.flowzati.archone.inventory.location.domain.entity.StockLocation;
import com.flowzati.archone.inventory.location.domain.enums.LocationUsageType;
import com.flowzati.archone.inventory.movement.application.invocation.PutBackStockCommand;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import com.flowzati.archone.inventory.movement.application.store.PutbackHoldStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveLineStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.entity.StockMoveLine;
import com.flowzati.archone.inventory.movement.domain.valueobject.PutbackHold;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 取消的訂單把已揀的貨放回儲位：不再占住，可以答應給別的訂單。
 *
 * <p>放回原儲位時現有數量不變；放到別的儲位時，那幾件連同入庫日與效期一起搬到那一格。
 */
@Service
public class PutBackStockUsecase {

    private final PutbackHoldStore putbackHoldStore;
    private final CommittableStockStore committableStockStore;
    private final StockQuantStore stockQuantStore;
    private final StockLocationStore stockLocationStore;
    private final StockMoveStore stockMoveStore;
    private final StockMoveLineStore stockMoveLineStore;
    private final StockRecordStore stockRecordStore;
    private final StockOperationRecordStore stockOperationRecordStore;
    private final StockAvailabilityIncreasedPublisher availabilityPublisher;
    private final BusinessClock clock;

    public PutBackStockUsecase(
            PutbackHoldStore putbackHoldStore,
            CommittableStockStore committableStockStore,
            StockQuantStore stockQuantStore,
            StockLocationStore stockLocationStore,
            StockMoveStore stockMoveStore,
            StockMoveLineStore stockMoveLineStore,
            StockRecordStore stockRecordStore,
            StockOperationRecordStore stockOperationRecordStore,
            StockAvailabilityIncreasedPublisher availabilityPublisher,
            BusinessClock clock) {
        this.putbackHoldStore = putbackHoldStore;
        this.committableStockStore = committableStockStore;
        this.stockQuantStore = stockQuantStore;
        this.stockLocationStore = stockLocationStore;
        this.stockMoveStore = stockMoveStore;
        this.stockMoveLineStore = stockMoveLineStore;
        this.stockRecordStore = stockRecordStore;
        this.stockOperationRecordStore = stockOperationRecordStore;
        this.availabilityPublisher = availabilityPublisher;
        this.clock = clock;
    }

    @Transactional
    public void execute(PutBackStockCommand command) {
        List<PutbackHold> holds = putbackHoldStore.lockByPickTaskId(command.pickTaskId());
        int remaining = holds.stream().mapToInt(PutbackHold::remaining).sum();
        if (command.quantity() > remaining) {
            throw new IllegalStateException("Only " + remaining + " units of pick task " + command.pickTaskId()
                    + " are waiting for putback, but " + command.quantity() + " were put back");
        }
        // 先鎖住同商品的全部庫存列，之後第一次讀到的就是最新的數量。
        committableStockStore.lockSameSkuInFacility(holds.getFirst().stockQuantId());
        StockLocation target = internalLocation(command.locationId());

        List<StockRecordChange> changes = new ArrayList<>();
        List<StockOperationRecord.Line> recordLines = new ArrayList<>();
        StockQuant putBackTo = null;
        int unallocated = command.quantity();
        for (PutbackHold hold : holds) {
            int quantity = Math.min(unallocated, hold.remaining());
            if (quantity == 0) {
                continue;
            }
            putbackHoldStore.updatePutBackQuantity(hold.putBack(quantity));
            StockQuant source = stockQuantStore.lockByIds(List.of(hold.stockQuantId())).stream()
                    .findFirst()
                    .orElseThrow(
                            () -> new IllegalStateException("Stock quant no longer exists: " + hold.stockQuantId()));
            source.unreserve(quantity);
            putBackTo = source.getLocationId().equals(target.getId())
                    ? source
                    : moveTo(target, source, quantity, command, changes);
            stockQuantStore.save(source);
            recordLines.add(new StockOperationRecord.Line(putBackTo.getId(), quantity));
            unallocated -= quantity;
        }

        if (!changes.isEmpty()) {
            stockRecordStore.save(StockRecord.putBack(
                    command.putbackId(), putBackTo.getOwnerId(), changes, command.putBackAt(), command.userId()));
        }
        stockOperationRecordStore.save(
                StockOperationRecord.putBack(holds.getFirst().stockOperationId(), recordLines, command.userId()));
        if (!putBackTo.isExpired(clock.today())) {
            availabilityPublisher.publish(new StockAvailabilityIncreased(
                    putBackTo.getOwnerId(),
                    target.getFacilityId(),
                    target.getId(),
                    putBackTo.getSkuCode(),
                    command.quantity(),
                    command.putBackAt()));
        }
    }

    private StockQuant moveTo(
            StockLocation target,
            StockQuant source,
            int quantity,
            PutBackStockCommand command,
            List<StockRecordChange> changes) {
        requireSameFacility(source.getLocationId(), target);
        StockQuant targetQuant = stockQuantStore
                .findByIdentity(
                        source.getOwnerId(),
                        target.getId(),
                        source.getSkuCode(),
                        source.getInDate(),
                        source.getExpiryDate())
                .orElseGet(() -> new StockQuant(
                        IdGenerator.nextId(),
                        source.getOwnerId(),
                        target.getId(),
                        source.getSkuCode(),
                        source.getInDate(),
                        source.getExpiryDate(),
                        0,
                        0,
                        null));
        StockMove move = StockMove.completedWithoutOperation(
                IdGenerator.nextId(),
                command.putbackId(),
                source.getOwnerId(),
                source.getSkuCode(),
                source.getLocationId(),
                target.getId(),
                quantity,
                command.putBackAt());
        StockMoveLine line = new StockMoveLine(IdGenerator.nextId(), move.getId(), source.getId(), quantity);
        changes.add(source.withdraw(quantity));
        changes.add(targetQuant.receive(new StockIncrease(line.id(), targetQuant.getId(), quantity)));
        stockQuantStore.save(targetQuant);
        stockMoveStore.saveAll(List.of(move));
        stockMoveLineStore.saveAll(List.of(line));
        return targetQuant;
    }

    private void requireSameFacility(UUID sourceLocationId, StockLocation target) {
        if (!internalLocation(sourceLocationId).getFacilityId().equals(target.getFacilityId())) {
            throw new IllegalStateException("Goods must be put back in the facility they were picked in");
        }
    }

    private StockLocation internalLocation(UUID locationId) {
        return stockLocationStore
                .findById(locationId)
                .filter(location -> location.getUsage() == LocationUsageType.INTERNAL)
                .orElseThrow(() -> new IllegalStateException("Stock location no longer exists: " + locationId));
    }
}

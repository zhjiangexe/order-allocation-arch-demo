package com.flowzati.archone.inventory.movement.application.service;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.ApplicationRuleViolationException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.balance.application.event.StockAvailabilityIncreased;
import com.flowzati.archone.inventory.balance.application.policy.StockWriteOrder;
import com.flowzati.archone.inventory.balance.application.port.StockAvailabilityIncreasedPublisher;
import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.application.store.StockRecordStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.balance.domain.enums.StockRecordType;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockIncrease;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecord;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecordChange;
import com.flowzati.archone.inventory.location.application.enums.StockLocationErrorCode;
import com.flowzati.archone.inventory.location.application.store.StockLocationStore;
import com.flowzati.archone.inventory.location.domain.entity.StockLocation;
import com.flowzati.archone.inventory.location.domain.enums.LocationUsageType;
import com.flowzati.archone.inventory.movement.application.enums.StockMovementErrorCode;
import com.flowzati.archone.inventory.movement.application.invocation.StockCorrectionDetails;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveLineStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.entity.StockMoveLine;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * 更正庫存：每次都以已完成的搬運改變數量，並留下誰、何時、原因、改前與改後。
 *
 * <p>這是 application component，不是 transaction owner；三種更正的 use case 各自負責交易。
 */
@Component
public class StockCorrectionService {

    private final StockQuantStore stockQuantStore;
    private final CommittableStockStore committableStockStore;
    private final StockLocationStore stockLocationStore;
    private final StockMoveStore stockMoveStore;
    private final StockMoveLineStore stockMoveLineStore;
    private final StockRecordStore stockRecordStore;
    private final StockAvailabilityIncreasedPublisher availabilityPublisher;
    private final BusinessClock clock;

    public StockCorrectionService(
            StockQuantStore stockQuantStore,
            CommittableStockStore committableStockStore,
            StockLocationStore stockLocationStore,
            StockMoveStore stockMoveStore,
            StockMoveLineStore stockMoveLineStore,
            StockRecordStore stockRecordStore,
            StockAvailabilityIncreasedPublisher availabilityPublisher,
            BusinessClock clock) {
        this.stockQuantStore = stockQuantStore;
        this.committableStockStore = committableStockStore;
        this.stockLocationStore = stockLocationStore;
        this.stockMoveStore = stockMoveStore;
        this.stockMoveLineStore = stockMoveLineStore;
        this.stockRecordStore = stockRecordStore;
        this.availabilityPublisher = availabilityPublisher;
        this.clock = clock;
    }

    /** 已經做過的同一筆更正；編號相同但內容不同時拒絕。 */
    public Optional<StockRecord> findCompleted(
            StockCorrectionDetails details, StockRecordType type, Predicate<List<StockRecordChange>> sameContent) {
        Optional<StockRecord> completed = stockRecordStore.findByReferenceId(details.correctionId());
        completed
                .filter(stockRecord -> stockRecord.type() != type
                        || !details.owners().includes(stockRecord.ownerId())
                        || !details.stockQuantId()
                                .equals(stockRecord.changes().getFirst().stockQuantId())
                        || !details.reason().equals(stockRecord.reason())
                        || !sameContent.test(stockRecord.changes()))
                .ifPresent(different -> {
                    throw new ApplicationConflictException(
                            StockMovementErrorCode.STOCK_CORRECTION_CONFLICT,
                            "Correction ID is already bound to a different request: " + details.correctionId());
                });
        return completed;
    }

    public StockQuant find(StockCorrectionDetails details) {
        return accessible(stockQuantStore.findById(details.stockQuantId()), details);
    }

    /** 鎖住並讀到最新的數量；必須是交易中第一次讀取這一列。 */
    public StockQuant lock(StockCorrectionDetails details) {
        committableStockStore.lockSameSkuInFacility(details.stockQuantId());
        return accessible(
                stockQuantStore.lockByIds(List.of(details.stockQuantId())).stream()
                        .findFirst(),
                details);
    }

    /** 多出來或少掉的數量，另一端是盤點調整的虛擬位置。 */
    public StockRecord changeQuantity(StockCorrectionDetails details, StockQuant quant, int actualOnHandQuantity) {
        Instant now = clock.instant();
        UUID adjustmentLocationId = adjustmentLocationId();
        int difference = actualOnHandQuantity - quant.getOnHandQuantity();
        Movement movement;
        StockRecordChange change;
        if (difference > 0) {
            movement = move(details, adjustmentLocationId, quant.getLocationId(), quant, difference, now);
            change = quant.receive(movement.increaseOf(quant));
        } else {
            requireUnreserved(quant, -difference);
            if (!quant.isExpired(clock.today())) {
                requireCommittable(quant, -difference);
            }
            movement = move(details, quant.getLocationId(), adjustmentLocationId, quant, -difference, now);
            change = quant.withdraw(-difference);
        }
        StockRecord stockRecord = save(
                details, StockRecordType.QUANTITY_CORRECTED, List.of(quant), List.of(movement), List.of(change), now);
        if (difference > 0) {
            publishAvailable(quant, difference, now);
        }
        return stockRecord;
    }

    /** 把一部分數量改到另一列；同貨主、儲位、入庫日與效期的那一列已存在就併入，否則新開。 */
    public StockRecord moveToBatch(
            StockCorrectionDetails details, StockRecordType type, int quantity, UUID locationId, LocalDate expiryDate) {
        Instant now = clock.instant();
        StockQuant found = find(details);
        Optional<UUID> existingTargetId = stockQuantStore
                .findByIdentity(found.getOwnerId(), locationId, found.getSkuCode(), found.getInDate(), expiryDate)
                .map(StockQuant::getId);
        committableStockStore.lockSameSkuInFacility(found.getId());
        List<StockQuant> locked =
                stockQuantStore.lockByIds(Stream.concat(Stream.of(found.getId()), existingTargetId.stream())
                        .toList());
        StockQuant source = lockedQuant(locked, found.getId());
        StockQuant target = existingTargetId
                .map(targetId -> lockedQuant(locked, targetId))
                .orElseGet(() -> emptyBatch(source, locationId, expiryDate));
        requireUnreserved(source, quantity);
        if (!source.isExpired(clock.today()) && target.isExpired(clock.today())) {
            requireCommittable(source, quantity);
        }

        List<Movement> movements = movementsBetween(details, source, target, quantity, now);
        List<StockRecordChange> changes = List.of(
                source.withdraw(quantity), target.receive(movements.getLast().increaseOf(target)));
        StockRecord stockRecord = save(details, type, List.of(source, target), movements, changes, now);
        boolean moreAllocatable =
                !source.getLocationId().equals(target.getLocationId()) || source.isExpired(clock.today());
        if (moreAllocatable) {
            publishAvailable(target, quantity, now);
        }
        return stockRecord;
    }

    public StockLocation internalLocation(UUID locationId) {
        return stockLocationStore
                .findById(locationId)
                .filter(location -> location.getUsage() == LocationUsageType.INTERNAL)
                .orElseThrow(() -> new NotFoundException(
                        StockLocationErrorCode.STOCK_LOCATION_NOT_FOUND, "Stock location not found: " + locationId));
    }

    /** 換儲位是一段直接的搬運；同一儲位改效期沒有起訖可寫，因此先移出、再以正確效期移入。 */
    private List<Movement> movementsBetween(
            StockCorrectionDetails details, StockQuant source, StockQuant target, int quantity, Instant now) {
        if (!source.getLocationId().equals(target.getLocationId())) {
            return List.of(move(details, source.getLocationId(), target.getLocationId(), source, quantity, now));
        }
        UUID adjustmentLocationId = adjustmentLocationId();
        return List.of(
                move(details, source.getLocationId(), adjustmentLocationId, source, quantity, now),
                move(details, adjustmentLocationId, target.getLocationId(), target, quantity, now));
    }

    private static Movement move(
            StockCorrectionDetails details,
            UUID fromLocationId,
            UUID toLocationId,
            StockQuant quant,
            int quantity,
            Instant now) {
        StockMove move = StockMove.completedWithoutOperation(
                IdGenerator.nextId(),
                details.correctionId(),
                quant.getOwnerId(),
                quant.getSkuCode(),
                fromLocationId,
                toLocationId,
                quantity,
                now);
        return new Movement(move, new StockMoveLine(IdGenerator.nextId(), move.getId(), quant.getId(), quantity));
    }

    private StockRecord save(
            StockCorrectionDetails details,
            StockRecordType type,
            List<StockQuant> quants,
            List<Movement> movements,
            List<StockRecordChange> changes,
            Instant now) {
        quants.stream().sorted(StockWriteOrder.BY_GLOBAL_ORDER).forEach(stockQuantStore::save);
        stockMoveStore.saveAll(movements.stream().map(Movement::move).toList());
        stockMoveLineStore.saveAll(movements.stream().map(Movement::line).toList());
        StockRecord stockRecord = StockRecord.corrected(
                type,
                details.correctionId(),
                quants.getFirst().getOwnerId(),
                changes,
                details.reason(),
                now,
                details.userId());
        stockRecordStore.save(stockRecord);
        return stockRecord;
    }

    /** 可以配給訂單的數量真的變多時才通知，讓等貨的訂單重新配貨。 */
    private void publishAvailable(StockQuant quant, int quantity, Instant now) {
        if (quant.isExpired(clock.today())) {
            return;
        }
        availabilityPublisher.publish(new StockAvailabilityIncreased(
                quant.getOwnerId(),
                internalLocation(quant.getLocationId()).getFacilityId(),
                quant.getLocationId(),
                quant.getSkuCode(),
                quantity,
                now));
    }

    private static void requireUnreserved(StockQuant quant, int quantity) {
        if (!quant.canReserve(quantity)) {
            throw new ApplicationRuleViolationException(
                    StockMovementErrorCode.STOCK_RESERVED,
                    "Only " + quant.availableToPromise() + " unreserved units can be corrected, but " + quantity
                            + " were requested");
        }
    }

    /** 這些數量可能已答應給訂單，只是還沒決定從哪個儲位拿；更正後剩下的貨必須仍夠出那些單。 */
    private void requireCommittable(StockQuant quant, int quantity) {
        UUID facilityId = internalLocation(quant.getLocationId()).getFacilityId();
        int committable = committableStockStore
                .lockAndFind(quant.getOwnerId(), facilityId, List.of(quant.getSkuCode()), clock.today())
                .get(quant.getSkuCode());
        if (committable < quantity) {
            throw new ApplicationRuleViolationException(
                    StockMovementErrorCode.STOCK_RESERVED,
                    "Only " + Math.max(0, committable) + " units are not promised to orders, but " + quantity
                            + " were requested");
        }
    }

    private static StockQuant accessible(Optional<StockQuant> quant, StockCorrectionDetails details) {
        return quant.filter(found -> details.owners().includes(found.getOwnerId()))
                .orElseThrow(() -> new NotFoundException(
                        StockMovementErrorCode.STOCK_QUANT_NOT_FOUND,
                        "Stock quant not found: " + details.stockQuantId()));
    }

    private static StockQuant lockedQuant(List<StockQuant> locked, UUID stockQuantId) {
        return locked.stream()
                .filter(quant -> quant.getId().equals(stockQuantId))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Stock quant no longer exists: " + stockQuantId));
    }

    private static StockQuant emptyBatch(StockQuant source, UUID locationId, LocalDate expiryDate) {
        return new StockQuant(
                IdGenerator.nextId(),
                source.getOwnerId(),
                locationId,
                source.getSkuCode(),
                source.getInDate(),
                expiryDate,
                0,
                0,
                null);
    }

    private UUID adjustmentLocationId() {
        return stockLocationStore
                .findVirtual(LocationUsageType.INVENTORY)
                .map(StockLocation::getId)
                .orElseThrow(() -> new IllegalStateException("The inventory adjustment location is not configured"));
    }

    private record Movement(StockMove move, StockMoveLine line) {

        StockIncrease increaseOf(StockQuant quant) {
            return new StockIncrease(line.id(), quant.getId(), line.quantity());
        }
    }
}

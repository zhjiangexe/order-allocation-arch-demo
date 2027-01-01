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
import com.flowzati.archone.inventory.movement.application.result.OpenRecount;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveLineStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockRecountStore;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.entity.StockMoveLine;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockCount;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockCountLine;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * 更正庫存：每次都以已完成的搬運改變數量，並留下誰、何時、原因、改前與改後。
 *
 * <p>這是 application component，不是 transaction owner；各個 use case 負責交易。
 */
@Component
public class StockCorrectionService {

    private final StockQuantStore stockQuantStore;
    private final CommittableStockStore committableStockStore;
    private final StockLocationStore stockLocationStore;
    private final StockMoveStore stockMoveStore;
    private final StockMoveLineStore stockMoveLineStore;
    private final StockRecordStore stockRecordStore;
    private final StockRecountStore stockRecountStore;
    private final StockAvailabilityIncreasedPublisher availabilityPublisher;
    private final BusinessClock clock;

    public StockCorrectionService(
            StockQuantStore stockQuantStore,
            CommittableStockStore committableStockStore,
            StockLocationStore stockLocationStore,
            StockMoveStore stockMoveStore,
            StockMoveLineStore stockMoveLineStore,
            StockRecordStore stockRecordStore,
            StockRecountStore stockRecountStore,
            StockAvailabilityIncreasedPublisher availabilityPublisher,
            BusinessClock clock) {
        this.stockQuantStore = stockQuantStore;
        this.committableStockStore = committableStockStore;
        this.stockLocationStore = stockLocationStore;
        this.stockMoveStore = stockMoveStore;
        this.stockMoveLineStore = stockMoveLineStore;
        this.stockRecordStore = stockRecordStore;
        this.stockRecountStore = stockRecountStore;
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

    /**
     * 照複查數到的差額更正這一格，不管原本答應給誰：貨真的不見了，帳就不能再算它在。已經答應、但因此不夠的訂單，
     * 放行時會回到等貨。
     *
     * @return 更正後這一格可以配給訂單的數量；過期的與已指定的不算
     */
    public int adjustToCount(OpenRecount recount, StockCount count, UUID userId, Instant at) {
        requireNothingAssigned(recount, count.lines());
        List<StockQuant> quants = new ArrayList<>(quantsAt(recount));
        List<StockQuant> changed = new ArrayList<>();
        List<Movement> movements = new ArrayList<>();
        List<StockRecordChange> changes = new ArrayList<>();
        UUID adjustmentLocationId = adjustmentLocationId();
        for (StockCountLine line : count.lines()) {
            if (line.difference() > 0) {
                StockQuant target = quants.stream()
                        .filter(quant -> Objects.equals(quant.getExpiryDate(), line.expiryDate()))
                        .findFirst()
                        .orElseGet(() -> foundBatch(recount, line.expiryDate()));
                Movement movement = move(
                        count.countId(), adjustmentLocationId, recount.locationId(), target, line.difference(), at);
                movements.add(movement);
                changes.add(target.receive(movement.increaseOf(target)));
                changed.add(target);
                if (!quants.contains(target)) {
                    quants.add(target);
                }
            }
            int missing = -line.difference();
            for (StockQuant quant : quants) {
                int quantity = Math.min(missing, quant.availableToPromise());
                if (quantity <= 0 || !Objects.equals(quant.getExpiryDate(), line.expiryDate())) {
                    continue;
                }
                movements.add(move(count.countId(), recount.locationId(), adjustmentLocationId, quant, quantity, at));
                changes.add(quant.withdraw(quantity));
                changed.add(quant);
                missing -= quantity;
            }
        }
        if (!changes.isEmpty()) {
            save(
                    changed,
                    movements,
                    StockRecord.recounted(count.countId(), recount.ownerId(), changes, count.note(), at, userId));
        }
        return quants.stream()
                .filter(quant -> !quant.isExpired(clock.today()))
                .mapToInt(StockQuant::availableToPromise)
                .sum();
    }

    /** 還有別張單要從這一格拿貨、而數到的不夠時，不能先把帳扣掉：要等那些單揀過，或揀不到而改從別格拿。 */
    public void requireNothingAssigned(OpenRecount recount, List<StockCountLine> lines) {
        List<StockQuant> quants = quantsAt(recount);
        for (StockCountLine line : lines) {
            int unassigned = quants.stream()
                    .filter(quant -> Objects.equals(quant.getExpiryDate(), line.expiryDate()))
                    .mapToInt(StockQuant::availableToPromise)
                    .sum();
            if (-line.difference() > unassigned) {
                throw new ApplicationRuleViolationException(
                        StockMovementErrorCode.STOCK_RECOUNT_STILL_ASSIGNED,
                        (-line.difference() - unassigned) + " missing units are still assigned to orders");
            }
        }
    }

    /** 晚入庫的在前：同一種效期分不出是哪一天入庫的，少掉時先扣晚的。 */
    private List<StockQuant> quantsAt(OpenRecount recount) {
        return stockQuantStore.lockAtLocation(recount.ownerId(), recount.locationId(), recount.skuCode()).stream()
                .sorted(Comparator.comparing(StockQuant::getInDate)
                        .thenComparing(StockQuant::getId)
                        .reversed())
                .toList();
    }

    /** 帳上沒有的效期，不知道何時入庫，算今天。 */
    private StockQuant foundBatch(OpenRecount recount, LocalDate expiryDate) {
        return new StockQuant(
                IdGenerator.nextId(),
                recount.ownerId(),
                recount.locationId(),
                recount.skuCode(),
                clock.today(),
                expiryDate,
                0,
                0,
                null);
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
        requireNotAwaitingConfirmation(source);
        requireNotAwaitingConfirmation(target);
        requireUnreserved(source, quantity);
        if (expiresLater(source, target)) {
            requireNotPromised(source, target.getExpiryDate(), quantity);
        }

        List<Movement> movements = movementsBetween(details, source, target, quantity, now);
        List<StockRecordChange> changes = List.of(
                source.withdraw(quantity), target.receive(movements.getLast().increaseOf(target)));
        StockRecord stockRecord = StockRecord.corrected(
                type, details.correctionId(), source.getOwnerId(), changes, details.reason(), now, details.userId());
        save(List.of(source, target), movements, stockRecord);
        boolean moreAllocatable =
                !source.getLocationId().equals(target.getLocationId()) || expiresLater(target, source);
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
            return List.of(move(
                    details.correctionId(), source.getLocationId(), target.getLocationId(), source, quantity, now));
        }
        UUID adjustmentLocationId = adjustmentLocationId();
        return List.of(
                move(details.correctionId(), source.getLocationId(), adjustmentLocationId, source, quantity, now),
                move(details.correctionId(), adjustmentLocationId, target.getLocationId(), target, quantity, now));
    }

    private static Movement move(
            UUID referenceId, UUID fromLocationId, UUID toLocationId, StockQuant quant, int quantity, Instant now) {
        StockMove move = StockMove.completedWithoutOperation(
                IdGenerator.nextId(),
                referenceId,
                quant.getOwnerId(),
                quant.getSkuCode(),
                fromLocationId,
                toLocationId,
                quantity,
                now);
        return new Movement(move, new StockMoveLine(IdGenerator.nextId(), move.getId(), quant.getId(), quantity));
    }

    private void save(List<StockQuant> quants, List<Movement> movements, StockRecord stockRecord) {
        quants.stream().sorted(StockWriteOrder.BY_GLOBAL_ORDER).distinct().forEach(stockQuantStore::save);
        stockMoveStore.saveAll(movements.stream().map(Movement::move).toList());
        stockMoveLineStore.saveAll(movements.stream().map(Movement::line).toList());
        stockRecordStore.save(stockRecord);
    }

    /** 已經數完、等別人確認時，架上沒動而帳先動，確認時就會更正錯。 */
    private void requireNotAwaitingConfirmation(StockQuant quant) {
        if (stockRecountStore.isAwaitingConfirmation(quant.getOwnerId(), quant.getLocationId(), quant.getSkuCode())) {
            throw new ApplicationConflictException(
                    StockMovementErrorCode.STOCK_RECOUNT_AWAITING_CONFIRMATION,
                    "A recount of this location is waiting for confirmation: " + quant.getLocationId());
        }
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

    private static boolean expiresLater(StockQuant quant, StockQuant other) {
        return quant.getExpiryDate() != null
                && other.getExpiryDate() != null
                && quant.getExpiryDate().isAfter(other.getExpiryDate());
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
    private void requireNotPromised(StockQuant quant, LocalDate earlierExpiryDate, int quantity) {
        UUID facilityId = internalLocation(quant.getLocationId()).getFacilityId();
        int committable = committableStockStore
                .lockAndFind(quant.getOwnerId(), facilityId, List.of(quant.getSkuCode()), clock.today())
                .get(quant.getSkuCode())
                .quantityMovableToEarlierExpiry(quant.getExpiryDate(), earlierExpiryDate);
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

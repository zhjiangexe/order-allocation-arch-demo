package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.StaleStateException;
import com.flowzati.archone.inventory.movement.application.enums.StockMovementErrorCode;
import com.flowzati.archone.inventory.movement.application.invocation.CountStockCommand;
import com.flowzati.archone.inventory.movement.application.result.OpenRecount;
import com.flowzati.archone.inventory.movement.application.result.RecountProduct;
import com.flowzati.archone.inventory.movement.application.result.ShelfStock;
import com.flowzati.archone.inventory.movement.application.service.StockCorrectionService;
import com.flowzati.archone.inventory.movement.application.service.StockRecountService;
import com.flowzati.archone.inventory.movement.application.store.StockRecountStore;
import com.flowzati.archone.inventory.movement.domain.policy.RecountConfirmationPolicy;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockCount;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockCountLine;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 記下架上數到幾件；差得不多就直接更正並解開，差太多就等另一個人確認。 */
@Service
public class CountStockUsecase {

    private final StockRecountService stockRecountService;
    private final StockCorrectionService stockCorrectionService;
    private final StockRecountStore stockRecountStore;
    private final RecountConfirmationPolicy confirmationPolicy;

    public CountStockUsecase(
            StockRecountService stockRecountService,
            StockCorrectionService stockCorrectionService,
            StockRecountStore stockRecountStore,
            RecountConfirmationPolicy confirmationPolicy) {
        this.stockRecountService = stockRecountService;
        this.stockCorrectionService = stockCorrectionService;
        this.stockRecountStore = stockRecountStore;
        this.confirmationPolicy = confirmationPolicy;
    }

    @Transactional
    public StockCount count(CountStockCommand command) {
        Optional<StockCount> recorded = findRecorded(command);
        if (recorded.isPresent()) {
            return recorded.orElseThrow();
        }
        OpenRecount recount = stockRecountService.lock(command.recountId(), command.owners());
        if (stockRecountStore.isAwaitingConfirmation(recount.ownerId(), recount.locationId(), recount.skuCode())) {
            throw new ApplicationConflictException(
                    StockMovementErrorCode.STOCK_RECOUNT_AWAITING_CONFIRMATION,
                    "The recount is already waiting for confirmation: " + recount.recountId());
        }
        ShelfStock shelf = stockRecountStore.findShelfStock(recount.ownerId(), recount.locationId(), recount.skuCode());
        if (!shelf.version().equals(command.shelfVersion())) {
            throw new StaleStateException(
                    StockMovementErrorCode.STOCK_CHANGED, "Goods were moved while counting: " + recount.recountId());
        }
        RecountProduct product = stockRecountStore.findProduct(recount.ownerId(), recount.skuCode());
        if (command.counted().stream().anyMatch(line -> (line.expiryDate() != null) != product.hasExpiryDate())) {
            throw new IllegalArgumentException("Expiry dates must match the product's expiry setting");
        }
        List<StockCountLine> lines = compare(shelf, command.counted());
        stockCorrectionService.requireNothingAssigned(recount, lines);
        StockCount count = StockCount.of(
                command.countId(),
                recount.recountId(),
                needsAnotherPerson(product, lines, command),
                lines,
                command.note(),
                command.countedAt(),
                command.userId());
        stockRecountStore.saveCount(count);
        if (!count.confirmationRequired()) {
            stockRecountService.apply(recount, count, command.userId(), command.countedAt());
        }
        return count;
    }

    /** 已經送出過的同一次結果；編號相同但內容不同時拒絕。 */
    private Optional<StockCount> findRecorded(CountStockCommand command) {
        Optional<StockCount> recorded = stockRecountStore.findCount(command.countId());
        recorded.filter(count -> !count.recountId().equals(command.recountId())
                        || !Objects.equals(count.countedBy(), command.userId())
                        || !Objects.equals(count.note(), command.note())
                        || command.counted().stream()
                                .anyMatch(line -> count.lines().stream()
                                        .noneMatch(saved -> Objects.equals(saved.expiryDate(), line.expiryDate())
                                                && saved.goodQuantity() == line.goodQuantity()
                                                && saved.damagedQuantity() == line.damagedQuantity())))
                .ifPresent(different -> {
                    throw new ApplicationConflictException(
                            StockMovementErrorCode.STOCK_CORRECTION_CONFLICT,
                            "Count ID is already bound to a different count: " + command.countId());
                });
        return recorded;
    }

    private static List<StockCountLine> compare(ShelfStock shelf, List<CountStockCommand.Counted> counted) {
        Map<LocalDate, CountStockCommand.Counted> countedByExpiry = new LinkedHashMap<>();
        counted.forEach(line -> countedByExpiry.put(line.expiryDate(), line));
        if (!countedByExpiry.keySet().containsAll(shelf.expiryDates())) {
            throw new IllegalArgumentException("Count every expiry date recorded at this location; enter 0 for none");
        }
        List<StockCountLine> lines = new ArrayList<>();
        countedByExpiry.forEach((expiryDate, line) -> lines.add(new StockCountLine(
                expiryDate,
                shelf.quantities().getOrDefault(expiryDate, 0),
                line.goodQuantity(),
                line.damagedQuantity())));
        return lines;
    }

    private boolean needsAnotherPerson(RecountProduct product, List<StockCountLine> lines, CountStockCommand command) {
        UUID userId = command.userId();
        // 沒有登入功能時不知道是誰，沒辦法累計。
        int alreadySelfConfirmed = userId == null
                ? 0
                : stockRecountStore.sumSelfConfirmedDifference(
                        userId, command.countedAt().minus(confirmationPolicy.rollingPeriod()));
        return confirmationPolicy.needsAnotherPerson(
                StockCount.totalDifference(lines), product.differenceLimit(), alreadySelfConfirmed);
    }
}

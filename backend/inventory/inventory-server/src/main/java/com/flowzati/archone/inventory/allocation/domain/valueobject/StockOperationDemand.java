package com.flowzati.archone.inventory.allocation.domain.valueobject;

import com.flowzati.archone.inventory.movement.domain.enums.MovementAssignmentPolicy;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Immutable atomic demand copied from one waiting or reserved operation and its moves. */
public record StockOperationDemand(
        UUID stockOperationId,
        UUID ownerId,
        UUID facilityId,
        MovementAssignmentPolicy policy,
        List<StockMoveDemand> moves) {

    public StockOperationDemand {
        if (stockOperationId == null
                || ownerId == null
                || facilityId == null
                || policy == null
                || moves == null
                || moves.isEmpty()) {
            throw new IllegalArgumentException("Stock operation demand requires operation, scope, policy and moves");
        }
        moves = moves.stream()
                .sorted(Comparator.comparingInt(StockMoveDemand::lineSequence))
                .toList();
        if (moves.stream().map(StockMoveDemand::moveId).distinct().count() != moves.size()) {
            throw new IllegalArgumentException("Stock operation demand contains duplicate moves");
        }
        if (moves.stream().map(StockMoveDemand::lineSequence).distinct().count() != moves.size()) {
            throw new IllegalArgumentException("Stock operation demand contains duplicate line sequences");
        }
    }

    public Set<String> skuCodes() {
        return moves.stream().map(StockMoveDemand::skuCode).collect(Collectors.toUnmodifiableSet());
    }

    /** 這張單的這個商品，收得下的最早效期。 */
    public LocalDate earliestExpiryOf(String skuCode) {
        return moves.stream()
                .filter(move -> move.skuCode().equals(skuCode))
                .map(StockMoveDemand::earliestExpiry)
                .min(Comparator.naturalOrder())
                .orElseThrow();
    }

    public SkuQuantities requiredQuantities() {
        var quantities = new java.util.LinkedHashMap<String, Integer>();
        for (StockMoveDemand move : moves) {
            quantities.merge(move.skuCode(), move.quantity(), Math::addExact);
        }
        return SkuQuantities.of(quantities);
    }
}

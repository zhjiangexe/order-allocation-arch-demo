package com.flowzati.archone.inventory.allocation.domain.service;

import com.flowzati.archone.inventory.allocation.domain.valueobject.ProposedMoveLine;
import com.flowzati.archone.inventory.allocation.domain.valueobject.SkuQuantities;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockAllocationProposal;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockAllocationSupply;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockMoveDemand;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockOperationDemand;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockQuantSupply;
import com.flowzati.archone.inventory.movement.domain.enums.MovementAssignmentPolicy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Repository-free deterministic SHIP_COMPLETE and FEFO move-to-quant planner. */
public class ShipCompleteFefoStockAllocationPlanner implements StockAllocationPlanner {

    @Override
    public StockAllocationProposal plan(StockOperationDemand demand, StockAllocationSupply supply) {
        if (demand == null || supply == null || demand.policy() != MovementAssignmentPolicy.SHIP_COMPLETE) {
            throw new IllegalArgumentException(
                    "Planner supports a SHIP_COMPLETE operation demand and allocation supply");
        }
        supply.requireCovers(demand.ownerId(), demand.facilityId(), demand.skuCodes());

        // 只產生不可變 Proposal；真正 reserve 必須留到 transaction 內重驗後執行。
        Map<String, FefoQueue> queues = new HashMap<>();
        Map<String, Integer> missing = new LinkedHashMap<>();
        List<ProposedMoveLine> proposedMoveLines = new ArrayList<>();
        // Move 按來源行順序處理；同 SKU 共用一條 FEFO queue，避免重複取用同一份 ATP。
        for (StockMoveDemand move : demand.moves()) {
            FefoQueue queue = queues.computeIfAbsent(move.skuCode(), sku -> new FefoQueue(supply.forSku(sku)));
            int shortage = queue.propose(move, proposedMoveLines);
            if (shortage > 0) {
                missing.merge(move.skuCode(), shortage, Math::addExact);
            }
        }
        // 任何一個商品不夠就整張不配，不產生部分預留。
        return missing.isEmpty()
                ? StockAllocationProposal.ready(demand, proposedMoveLines)
                : StockAllocationProposal.insufficient(demand, SkuQuantities.of(missing));
    }

    private static final class FefoQueue {

        private final List<StockQuantSupply> supplies;
        private final int[] remaining;

        private FefoQueue(List<StockQuantSupply> fefoSupplies) {
            supplies = fefoSupplies;
            remaining = fefoSupplies.stream()
                    .mapToInt(StockQuantSupply::availableToPromise)
                    .toArray();
        }

        /**
         * 從最快到期、但這一筆還收的貨開始拿。太舊的留給收得下的單。
         *
         * @return 還缺的數量
         */
        private int propose(StockMoveDemand move, List<ProposedMoveLine> proposedMoveLines) {
            int missing = move.quantity();
            for (int index = 0; index < supplies.size() && missing > 0; index++) {
                int quantity = Math.min(missing, remaining[index]);
                if (quantity == 0 || !supplies.get(index).isAcceptableFor(move)) {
                    continue;
                }
                proposedMoveLines.add(
                        new ProposedMoveLine(move.moveId(), supplies.get(index).stockQuantId(), quantity));
                remaining[index] -= quantity;
                missing -= quantity;
            }
            return missing;
        }
    }
}

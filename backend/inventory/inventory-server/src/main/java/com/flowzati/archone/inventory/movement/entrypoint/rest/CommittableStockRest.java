package com.flowzati.archone.inventory.movement.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.inventory.movement.application.usecase.ListCommittableStockUsecase;
import com.flowzati.archone.inventory.movement.entrypoint.rest.response.CommittableStockResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 每個商品已保留給訂單、還沒決定儲位的數量；這個數字不屬於任何一批，因此和 {@code /stock-quants} 分開。 */
@RestController
@RequestMapping("/committable-stock")
public class CommittableStockRest {

    private final ListCommittableStockUsecase listCommittableStockUsecase;
    private final CurrentUserAccess currentUserAccess;

    public CommittableStockRest(
            ListCommittableStockUsecase listCommittableStockUsecase, CurrentUserAccess currentUserAccess) {
        this.listCommittableStockUsecase = listCommittableStockUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    @GetMapping
    public List<CommittableStockResponse> list(
            @RequestParam(name = "ownerId") UUID ownerId, @RequestParam(name = "facilityId") UUID facilityId) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        return listCommittableStockUsecase.list(ownerId, facilityId).stream()
                .map(CommittableStockResponse::from)
                .toList();
    }
}

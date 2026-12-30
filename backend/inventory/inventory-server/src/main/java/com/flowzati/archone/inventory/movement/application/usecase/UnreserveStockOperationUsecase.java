package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.inventory.movement.application.event.StockOperationLifecycleChanged;
import com.flowzati.archone.inventory.movement.application.event.StockOperationLifecycleSnapshot;
import com.flowzati.archone.inventory.movement.application.invocation.UnreserveStockOperationCommand;
import com.flowzati.archone.inventory.movement.application.port.StockOperationLifecycleChangedPublisher;
import com.flowzati.archone.inventory.movement.application.service.StockOperationUnreserveService;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 釋放一張作業目前的預留（保留作業與 move 的身分），並發布「已釋放」。 */
@Service
public class UnreserveStockOperationUsecase {

    private final StockOperationUnreserveService stockOperationUnreserveService;
    private final StockOperationLifecycleChangedPublisher lifecyclePublisher;

    public UnreserveStockOperationUsecase(
            StockOperationUnreserveService stockOperationUnreserveService,
            StockOperationLifecycleChangedPublisher lifecyclePublisher) {
        this.stockOperationUnreserveService = stockOperationUnreserveService;
        this.lifecyclePublisher = lifecyclePublisher;
    }

    /**
     * @return {@code true} when this call unreserves an assigned group; {@code false} when the group is
     *     already confirmed and holds no reservation.
     */
    @Transactional
    public boolean execute(UnreserveStockOperationCommand command) {
        Optional<StockOperationLifecycleSnapshot> unreserved =
                stockOperationUnreserveService.unreserve(command.stockOperationId(), command.occurredAt());
        unreserved.ifPresent(
                snapshot -> lifecyclePublisher.publish(StockOperationLifecycleChanged.unreserved(snapshot)));
        return unreserved.isPresent();
    }
}

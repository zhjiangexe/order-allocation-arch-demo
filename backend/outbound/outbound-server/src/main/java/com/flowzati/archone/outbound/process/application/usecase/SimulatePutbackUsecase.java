package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.process.application.invocation.ConfirmGoodsFoundCommand;
import com.flowzati.archone.outbound.process.application.invocation.PutBackGoodsCommand;
import com.flowzati.archone.outbound.process.application.invocation.SimulatePutbackCommand;
import com.flowzati.archone.outbound.process.application.service.PutbackService;
import com.flowzati.archone.outbound.putback.application.store.PutbackWorkStore;
import com.flowzati.archone.outbound.putback.domain.entity.PutbackLine;
import com.flowzati.archone.outbound.putback.domain.valueobject.FoundGoods;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 模擬現場找到取消的單拿走的貨，並全部放回原本的儲位；串接正式的 use cases，規則與人員操作相同。 */
@Service
public class SimulatePutbackUsecase {

    private final PutbackWorkStore putbackWorkStore;
    private final PutbackService putbackService;
    private final ConfirmGoodsFoundUsecase confirmGoodsFoundUsecase;
    private final PutBackGoodsUsecase putBackGoodsUsecase;

    public SimulatePutbackUsecase(
            PutbackWorkStore putbackWorkStore,
            PutbackService putbackService,
            ConfirmGoodsFoundUsecase confirmGoodsFoundUsecase,
            PutBackGoodsUsecase putBackGoodsUsecase) {
        this.putbackWorkStore = putbackWorkStore;
        this.putbackService = putbackService;
        this.confirmGoodsFoundUsecase = confirmGoodsFoundUsecase;
        this.putBackGoodsUsecase = putBackGoodsUsecase;
    }

    @Transactional
    public void handle(SimulatePutbackCommand command) {
        UUID shipmentId = command.shipmentId();
        Instant processedAt = command.processedAt();
        UUID putbackWorkId = putbackWorkStore
                .findIdByShipmentId(shipmentId)
                .orElseThrow(() -> new IllegalStateException("Cancelling shipment has no putback work: " + shipmentId));
        List<PutbackLine> lines = putbackService
                .lock(putbackWorkId, AccessibleOwners.all())
                .work()
                .lines();
        confirmGoodsFoundUsecase.handle(new ConfirmGoodsFoundCommand(
                putbackWorkId,
                AccessibleOwners.all(),
                null,
                lines.stream()
                        .map(line -> new FoundGoods(line.pickTaskId(), line.pickedQuantity(), null))
                        .toList(),
                processedAt));
        lines.forEach(line -> putBackGoodsUsecase.handle(new PutBackGoodsCommand(
                putbackWorkId,
                AccessibleOwners.all(),
                null,
                IdGenerator.nextId(),
                line.pickTaskId(),
                line.sourceLocationId(),
                line.skuCode(),
                line.pickedQuantity(),
                null,
                processedAt)));
    }
}

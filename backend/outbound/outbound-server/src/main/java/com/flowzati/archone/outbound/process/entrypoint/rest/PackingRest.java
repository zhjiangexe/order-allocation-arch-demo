package com.flowzati.archone.outbound.process.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.process.application.invocation.ChangeCartonShippingDetailsCommand;
import com.flowzati.archone.outbound.process.application.invocation.CompletePackingCommand;
import com.flowzati.archone.outbound.process.application.invocation.GetPackingQuery;
import com.flowzati.archone.outbound.process.application.invocation.PackCartonsCommand;
import com.flowzati.archone.outbound.process.application.invocation.RemoveCartonsCommand;
import com.flowzati.archone.outbound.process.application.invocation.StartPackingCommand;
import com.flowzati.archone.outbound.process.application.usecase.ChangeCartonShippingDetailsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CompletePackingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.GetPackingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ListCartonRecordsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.PackCartonsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.RemoveCartonsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.StartPackingUsecase;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.ChangeCartonShippingDetailsRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.PackCartonsRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.RemoveCartonsRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.CartonRecordResponse;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.PackingResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 人員包裝：開始、建箱、改物流單號與重量、移除箱子、完成；每個動作都回傳這張單包裝的最新內容。 */
@RestController
public class PackingRest {

    private final GetPackingUsecase getPackingUsecase;
    private final StartPackingUsecase startPackingUsecase;
    private final PackCartonsUsecase packCartonsUsecase;
    private final ChangeCartonShippingDetailsUsecase changeCartonShippingDetailsUsecase;
    private final RemoveCartonsUsecase removeCartonsUsecase;
    private final CompletePackingUsecase completePackingUsecase;
    private final ListCartonRecordsUsecase listCartonRecordsUsecase;
    private final CurrentUserAccess currentUserAccess;
    private final BusinessClock clock;

    public PackingRest(
            GetPackingUsecase getPackingUsecase,
            StartPackingUsecase startPackingUsecase,
            PackCartonsUsecase packCartonsUsecase,
            ChangeCartonShippingDetailsUsecase changeCartonShippingDetailsUsecase,
            RemoveCartonsUsecase removeCartonsUsecase,
            CompletePackingUsecase completePackingUsecase,
            ListCartonRecordsUsecase listCartonRecordsUsecase,
            CurrentUserAccess currentUserAccess,
            BusinessClock clock) {
        this.getPackingUsecase = getPackingUsecase;
        this.startPackingUsecase = startPackingUsecase;
        this.packCartonsUsecase = packCartonsUsecase;
        this.changeCartonShippingDetailsUsecase = changeCartonShippingDetailsUsecase;
        this.removeCartonsUsecase = removeCartonsUsecase;
        this.completePackingUsecase = completePackingUsecase;
        this.listCartonRecordsUsecase = listCartonRecordsUsecase;
        this.currentUserAccess = currentUserAccess;
        this.clock = clock;
    }

    /** 打開或重新整理包裝畫面；箱號標籤的列印頁也用這一份。 */
    @GetMapping("/shipments/{shipmentId}/packing")
    public PackingResponse get(@PathVariable(name = "shipmentId") UUID shipmentId) {
        return PackingResponse.from(
                getPackingUsecase.get(new GetPackingQuery(shipmentId, currentUserAccess.accessibleOwners())));
    }

    /** 已經開始的單再送一次，回傳目前的內容。 */
    @PostMapping("/shipments/{shipmentId}/packing/start")
    public PackingResponse start(@PathVariable(name = "shipmentId") UUID shipmentId) {
        return PackingResponse.from(startPackingUsecase.handle(new StartPackingCommand(
                shipmentId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                clock.instant())));
    }

    @PostMapping("/shipments/{shipmentId}/packing/cartons")
    public PackingResponse packCartons(
            @PathVariable(name = "shipmentId") UUID shipmentId, @Valid @RequestBody PackCartonsRequest request) {
        return PackingResponse.from(packCartonsUsecase.handle(new PackCartonsCommand(
                shipmentId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.requestId(),
                request.cartonCount(),
                request.lines().stream()
                        .map(line -> new PackCartonsCommand.Line(line.skuCode(), line.quantity()))
                        .toList(),
                request.trackingNo(),
                request.weightGrams(),
                clock.instant())));
    }

    @PutMapping("/shipments/{shipmentId}/packing/cartons/{cartonId}/shipping-details")
    public PackingResponse changeShippingDetails(
            @PathVariable(name = "shipmentId") UUID shipmentId,
            @PathVariable(name = "cartonId") UUID cartonId,
            @Valid @RequestBody ChangeCartonShippingDetailsRequest request) {
        return PackingResponse.from(changeCartonShippingDetailsUsecase.handle(new ChangeCartonShippingDetailsCommand(
                shipmentId,
                cartonId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.trackingNo(),
                request.weightGrams())));
    }

    /** 移除一個或多個箱子，要寫原因；箱子的資料留著。 */
    @PostMapping("/shipments/{shipmentId}/packing/carton-removals")
    public PackingResponse removeCartons(
            @PathVariable(name = "shipmentId") UUID shipmentId, @Valid @RequestBody RemoveCartonsRequest request) {
        return PackingResponse.from(removeCartonsUsecase.handle(new RemoveCartonsCommand(
                shipmentId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.cartonIds(),
                request.reason())));
    }

    /** 還有問題沒解決時拒絕；有哪些問題看 {@code GET /shipments/{shipmentId}/packing} 的 {@code problems}。 */
    @PostMapping("/shipments/{shipmentId}/packing/complete")
    public PackingResponse complete(@PathVariable(name = "shipmentId") UUID shipmentId) {
        return PackingResponse.from(completePackingUsecase.handle(new CompletePackingCommand(
                shipmentId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                clock.instant())));
    }

    @GetMapping("/cartons/{cartonId}/records")
    public List<CartonRecordResponse> records(@PathVariable(name = "cartonId") UUID cartonId) {
        return listCartonRecordsUsecase.list(cartonId, currentUserAccess.accessibleOwners()).stream()
                .map(CartonRecordResponse::from)
                .toList();
    }
}

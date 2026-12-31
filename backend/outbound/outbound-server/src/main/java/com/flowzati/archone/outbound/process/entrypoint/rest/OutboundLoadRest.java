package com.flowzati.archone.outbound.process.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.loading.application.invocation.ChangeOutboundLoadCommand;
import com.flowzati.archone.outbound.loading.application.invocation.OpenOutboundLoadCommand;
import com.flowzati.archone.outbound.loading.application.usecase.ChangeOutboundLoadUsecase;
import com.flowzati.archone.outbound.loading.application.usecase.ListOutboundLoadRecordsUsecase;
import com.flowzati.archone.outbound.loading.application.usecase.OpenOutboundLoadUsecase;
import com.flowzati.archone.outbound.loading.domain.valueobject.OutboundLoadDetails;
import com.flowzati.archone.outbound.process.application.invocation.AddShipmentsToLoadCommand;
import com.flowzati.archone.outbound.process.application.invocation.RemoveShipmentFromLoadCommand;
import com.flowzati.archone.outbound.process.application.usecase.AddShipmentsToLoadUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ListOutboundLoadsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.RemoveShipmentFromLoadUsecase;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.AddShipmentsToLoadRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.ChangeOutboundLoadRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.OpenOutboundLoadRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.RemoveShipmentFromLoadRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.AddShipmentsToLoadResponse;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.OutboundLoadActionResponse;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.OutboundLoadRecordResponse;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.OutboundLoadResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 班車：開車、換門口或時間、把出貨單排進來或移出；每次都留下紀錄。 */
@RestController
@RequestMapping("/facilities/{facilityId}/outbound-loads")
public class OutboundLoadRest {

    private final ListOutboundLoadsUsecase listOutboundLoadsUsecase;
    private final OpenOutboundLoadUsecase openOutboundLoadUsecase;
    private final ChangeOutboundLoadUsecase changeOutboundLoadUsecase;
    private final AddShipmentsToLoadUsecase addShipmentsToLoadUsecase;
    private final RemoveShipmentFromLoadUsecase removeShipmentFromLoadUsecase;
    private final ListOutboundLoadRecordsUsecase listOutboundLoadRecordsUsecase;
    private final CurrentUserAccess currentUserAccess;
    private final BusinessClock clock;

    public OutboundLoadRest(
            ListOutboundLoadsUsecase listOutboundLoadsUsecase,
            OpenOutboundLoadUsecase openOutboundLoadUsecase,
            ChangeOutboundLoadUsecase changeOutboundLoadUsecase,
            AddShipmentsToLoadUsecase addShipmentsToLoadUsecase,
            RemoveShipmentFromLoadUsecase removeShipmentFromLoadUsecase,
            ListOutboundLoadRecordsUsecase listOutboundLoadRecordsUsecase,
            CurrentUserAccess currentUserAccess,
            BusinessClock clock) {
        this.listOutboundLoadsUsecase = listOutboundLoadsUsecase;
        this.openOutboundLoadUsecase = openOutboundLoadUsecase;
        this.changeOutboundLoadUsecase = changeOutboundLoadUsecase;
        this.addShipmentsToLoadUsecase = addShipmentsToLoadUsecase;
        this.removeShipmentFromLoadUsecase = removeShipmentFromLoadUsecase;
        this.listOutboundLoadRecordsUsecase = listOutboundLoadRecordsUsecase;
        this.currentUserAccess = currentUserAccess;
        this.clock = clock;
    }

    /** 依預計離開時間排序，每班車附上要載走的出貨單與集貨進度。 */
    @GetMapping
    public List<OutboundLoadResponse> list(@PathVariable(name = "facilityId") UUID facilityId) {
        return listOutboundLoadsUsecase.list(facilityId, currentUserAccess.accessibleOwners()).stream()
                .map(OutboundLoadResponse::from)
                .toList();
    }

    @PostMapping
    public OutboundLoadActionResponse open(
            @PathVariable(name = "facilityId") UUID facilityId, @Valid @RequestBody OpenOutboundLoadRequest request) {
        return new OutboundLoadActionResponse(
                request.loadId(),
                openOutboundLoadUsecase.handle(new OpenOutboundLoadCommand(
                        request.loadId(),
                        facilityId,
                        request.deliveryMethod(),
                        request.carrierId(),
                        new OutboundLoadDetails(request.dockDoorId(), request.plannedDepartureAt()),
                        userId(),
                        clock.instant())));
    }

    /** 換門口或改時間，要寫原因。 */
    @PutMapping("/{loadId}")
    public OutboundLoadActionResponse change(
            @PathVariable(name = "facilityId") UUID facilityId,
            @PathVariable(name = "loadId") UUID loadId,
            @Valid @RequestBody ChangeOutboundLoadRequest request) {
        return new OutboundLoadActionResponse(
                loadId,
                changeOutboundLoadUsecase.handle(new ChangeOutboundLoadCommand(
                        facilityId,
                        loadId,
                        new OutboundLoadDetails(request.dockDoorId(), request.plannedDepartureAt()),
                        request.reason(),
                        userId(),
                        clock.instant())));
    }

    @PostMapping("/{loadId}/shipments")
    public AddShipmentsToLoadResponse addShipments(
            @PathVariable(name = "facilityId") UUID facilityId,
            @PathVariable(name = "loadId") UUID loadId,
            @Valid @RequestBody AddShipmentsToLoadRequest request) {
        return AddShipmentsToLoadResponse.from(addShipmentsToLoadUsecase.handle(new AddShipmentsToLoadCommand(
                facilityId,
                loadId,
                request.shipmentIds(),
                currentUserAccess.accessibleOwners(),
                userId(),
                clock.instant())));
    }

    /** 移出排錯的出貨單，要寫原因。 */
    @PostMapping("/{loadId}/shipment-removals")
    public OutboundLoadActionResponse removeShipment(
            @PathVariable(name = "facilityId") UUID facilityId,
            @PathVariable(name = "loadId") UUID loadId,
            @Valid @RequestBody RemoveShipmentFromLoadRequest request) {
        removeShipmentFromLoadUsecase.handle(new RemoveShipmentFromLoadCommand(
                facilityId,
                loadId,
                request.shipmentId(),
                currentUserAccess.accessibleOwners(),
                request.reason(),
                userId(),
                clock.instant()));
        return new OutboundLoadActionResponse(loadId, true);
    }

    /** 由新到舊。 */
    @GetMapping("/{loadId}/records")
    public List<OutboundLoadRecordResponse> listRecords(
            @PathVariable(name = "facilityId") UUID facilityId, @PathVariable(name = "loadId") UUID loadId) {
        return listOutboundLoadRecordsUsecase.listByLoad(facilityId, loadId).stream()
                .map(OutboundLoadRecordResponse::from)
                .toList();
    }

    private UUID userId() {
        return currentUserAccess.userId().orElse(null);
    }
}

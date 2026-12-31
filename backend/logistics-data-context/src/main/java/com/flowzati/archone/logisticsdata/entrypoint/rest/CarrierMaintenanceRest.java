package com.flowzati.archone.logisticsdata.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.logisticsdata.application.invocation.CreateCarrierCommand;
import com.flowzati.archone.logisticsdata.application.invocation.UpdateCarrierCommand;
import com.flowzati.archone.logisticsdata.application.usecase.CreateCarrierUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.ListCarrierRecordsUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.ListCarriersUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.UpdateCarrierUsecase;
import com.flowzati.archone.logisticsdata.domain.valueobject.CarrierDetails;
import com.flowzati.archone.logisticsdata.entrypoint.rest.request.CreateCarrierRequest;
import com.flowzati.archone.logisticsdata.entrypoint.rest.request.UpdateCarrierRequest;
import com.flowzati.archone.logisticsdata.entrypoint.rest.response.CarrierRecordResponse;
import com.flowzati.archone.logisticsdata.entrypoint.rest.response.CarrierResponse;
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

/** 倉庫人員新增、修改與停用物流商；每次都留下紀錄。下單的人只讀清單。 */
@RestController
@RequestMapping("/carriers")
public class CarrierMaintenanceRest {

    private final ListCarriersUsecase listCarriersUsecase;
    private final CreateCarrierUsecase createCarrierUsecase;
    private final UpdateCarrierUsecase updateCarrierUsecase;
    private final ListCarrierRecordsUsecase listCarrierRecordsUsecase;
    private final CurrentUserAccess currentUserAccess;

    public CarrierMaintenanceRest(
            ListCarriersUsecase listCarriersUsecase,
            CreateCarrierUsecase createCarrierUsecase,
            UpdateCarrierUsecase updateCarrierUsecase,
            ListCarrierRecordsUsecase listCarrierRecordsUsecase,
            CurrentUserAccess currentUserAccess) {
        this.listCarriersUsecase = listCarriersUsecase;
        this.createCarrierUsecase = createCarrierUsecase;
        this.updateCarrierUsecase = updateCarrierUsecase;
        this.listCarrierRecordsUsecase = listCarrierRecordsUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    /** 全部物流商，包含已停用的，以代碼遞增排序。 */
    @GetMapping
    public List<CarrierResponse> list() {
        return listCarriersUsecase.list().stream().map(CarrierResponse::from).toList();
    }

    @PostMapping
    public CarrierResponse create(@Valid @RequestBody CreateCarrierRequest request) {
        CarrierDetails details = new CarrierDetails(
                request.code(), request.name(), request.weightRequired(), request.sharedTrackingNoAllowed(), false);
        return CarrierResponse.from(createCarrierUsecase.create(new CreateCarrierCommand(userId(), details)));
    }

    @PutMapping("/{carrierId}")
    public CarrierResponse update(
            @PathVariable(name = "carrierId") UUID carrierId, @Valid @RequestBody UpdateCarrierRequest request) {
        CarrierDetails details = new CarrierDetails(
                request.code(),
                request.name(),
                request.weightRequired(),
                request.sharedTrackingNoAllowed(),
                request.disabled());
        return CarrierResponse.from(
                updateCarrierUsecase.update(new UpdateCarrierCommand(carrierId, userId(), details, request.reason())));
    }

    /** 由新到舊。 */
    @GetMapping("/{carrierId}/records")
    public List<CarrierRecordResponse> listRecords(@PathVariable(name = "carrierId") UUID carrierId) {
        return listCarrierRecordsUsecase.listByCarrier(carrierId).stream()
                .map(CarrierRecordResponse::from)
                .toList();
    }

    private UUID userId() {
        return currentUserAccess.userId().orElse(null);
    }
}

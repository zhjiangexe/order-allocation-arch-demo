package com.flowzati.archone.outbound.settings.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.outbound.settings.application.invocation.UpdateOutboundSettingsCommand;
import com.flowzati.archone.outbound.settings.application.usecase.GetOutboundSettingsUsecase;
import com.flowzati.archone.outbound.settings.application.usecase.ListOutboundSettingsRecordsUsecase;
import com.flowzati.archone.outbound.settings.application.usecase.UpdateOutboundSettingsUsecase;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettings;
import com.flowzati.archone.outbound.settings.entrypoint.rest.request.UpdateOutboundSettingsRequest;
import com.flowzati.archone.outbound.settings.entrypoint.rest.response.OutboundSettingsRecordResponse;
import com.flowzati.archone.outbound.settings.entrypoint.rest.response.OutboundSettingsResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 倉庫人員查看與修改一座倉庫的出貨設定；每次修改都留下紀錄。 */
@RestController
@RequestMapping("/facilities/{facilityId}/outbound-settings")
public class OutboundSettingsRest {

    private final GetOutboundSettingsUsecase getOutboundSettingsUsecase;
    private final UpdateOutboundSettingsUsecase updateOutboundSettingsUsecase;
    private final ListOutboundSettingsRecordsUsecase listOutboundSettingsRecordsUsecase;
    private final CurrentUserAccess currentUserAccess;

    public OutboundSettingsRest(
            GetOutboundSettingsUsecase getOutboundSettingsUsecase,
            UpdateOutboundSettingsUsecase updateOutboundSettingsUsecase,
            ListOutboundSettingsRecordsUsecase listOutboundSettingsRecordsUsecase,
            CurrentUserAccess currentUserAccess) {
        this.getOutboundSettingsUsecase = getOutboundSettingsUsecase;
        this.updateOutboundSettingsUsecase = updateOutboundSettingsUsecase;
        this.listOutboundSettingsRecordsUsecase = listOutboundSettingsRecordsUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    @GetMapping
    public OutboundSettingsResponse get(@PathVariable(name = "facilityId") UUID facilityId) {
        return OutboundSettingsResponse.from(facilityId, getOutboundSettingsUsecase.get(facilityId));
    }

    @PutMapping
    public OutboundSettingsResponse update(
            @PathVariable(name = "facilityId") UUID facilityId,
            @Valid @RequestBody UpdateOutboundSettingsRequest request) {
        return OutboundSettingsResponse.from(
                facilityId,
                updateOutboundSettingsUsecase.update(new UpdateOutboundSettingsCommand(
                        facilityId,
                        currentUserAccess.userId().orElse(null),
                        new OutboundSettings(request.stagingRequired()),
                        request.reason())));
    }

    /** 由新到舊。 */
    @GetMapping("/records")
    public List<OutboundSettingsRecordResponse> listRecords(@PathVariable(name = "facilityId") UUID facilityId) {
        return listOutboundSettingsRecordsUsecase.listByFacility(facilityId).stream()
                .map(OutboundSettingsRecordResponse::from)
                .toList();
    }
}

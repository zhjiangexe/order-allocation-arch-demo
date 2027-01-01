package com.flowzati.archone.outbound.process.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.process.application.invocation.ConfirmGoodsFoundCommand;
import com.flowzati.archone.outbound.process.application.invocation.ListPutbackWorksQuery;
import com.flowzati.archone.outbound.process.application.invocation.PutBackGoodsCommand;
import com.flowzati.archone.outbound.process.application.invocation.ReportUnreturnedGoodsCommand;
import com.flowzati.archone.outbound.process.application.usecase.ConfirmGoodsFoundUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ListPutbackWorksUsecase;
import com.flowzati.archone.outbound.process.application.usecase.PutBackGoodsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ReportUnreturnedGoodsUsecase;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.ConfirmGoodsFoundRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.PutBackGoodsRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.ReportUnreturnedGoodsRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.PutbackWorkResponse;
import com.flowzati.archone.outbound.putback.domain.valueobject.FoundGoods;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 放回：訂單取消時已經拿走的貨，先回報找到，再一筆一筆放回儲位。 */
@RestController
public class PutbackRest {

    private final ListPutbackWorksUsecase listPutbackWorksUsecase;
    private final ConfirmGoodsFoundUsecase confirmGoodsFoundUsecase;
    private final PutBackGoodsUsecase putBackGoodsUsecase;
    private final ReportUnreturnedGoodsUsecase reportUnreturnedGoodsUsecase;
    private final CurrentUserAccess currentUserAccess;
    private final BusinessClock clock;

    public PutbackRest(
            ListPutbackWorksUsecase listPutbackWorksUsecase,
            ConfirmGoodsFoundUsecase confirmGoodsFoundUsecase,
            PutBackGoodsUsecase putBackGoodsUsecase,
            ReportUnreturnedGoodsUsecase reportUnreturnedGoodsUsecase,
            CurrentUserAccess currentUserAccess,
            BusinessClock clock) {
        this.listPutbackWorksUsecase = listPutbackWorksUsecase;
        this.confirmGoodsFoundUsecase = confirmGoodsFoundUsecase;
        this.putBackGoodsUsecase = putBackGoodsUsecase;
        this.reportUnreturnedGoodsUsecase = reportUnreturnedGoodsUsecase;
        this.currentUserAccess = currentUserAccess;
        this.clock = clock;
    }

    /** 沒有權限的倉庫與沒有貨要放回一樣回傳空的。 */
    @GetMapping("/facilities/{facilityId}/putback-works")
    public List<PutbackWorkResponse> list(@PathVariable(name = "facilityId") UUID facilityId) {
        if (!currentUserAccess.canAccessFacility(facilityId)) {
            return List.of();
        }
        return listPutbackWorksUsecase
                .list(new ListPutbackWorksQuery(facilityId, currentUserAccess.accessibleOwners()))
                .stream()
                .map(PutbackWorkResponse::from)
                .toList();
    }

    @PostMapping("/putback-works/{putbackWorkId}/found")
    public PutbackWorkResponse confirmFound(
            @PathVariable(name = "putbackWorkId") UUID putbackWorkId,
            @Valid @RequestBody ConfirmGoodsFoundRequest request) {
        return PutbackWorkResponse.from(confirmGoodsFoundUsecase.handle(new ConfirmGoodsFoundCommand(
                putbackWorkId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.lines().stream()
                        .map(line -> new FoundGoods(line.pickTaskId(), line.quantity(), line.reason()))
                        .toList(),
                clock.instant())));
    }

    @PostMapping("/putback-works/{putbackWorkId}/putbacks")
    public PutbackWorkResponse putBack(
            @PathVariable(name = "putbackWorkId") UUID putbackWorkId, @Valid @RequestBody PutBackGoodsRequest request) {
        return PutbackWorkResponse.from(putBackGoodsUsecase.handle(new PutBackGoodsCommand(
                putbackWorkId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.putbackId(),
                request.pickTaskId(),
                request.locationId(),
                request.scannedSkuCode(),
                request.quantity(),
                request.unscannableReason(),
                clock.instant())));
    }

    /** 放不回儲位的貨，例如搬回來才發現壞了。 */
    @PostMapping("/putback-works/{putbackWorkId}/unreturned-goods")
    public PutbackWorkResponse reportUnreturned(
            @PathVariable(name = "putbackWorkId") UUID putbackWorkId,
            @Valid @RequestBody ReportUnreturnedGoodsRequest request) {
        return PutbackWorkResponse.from(reportUnreturnedGoodsUsecase.handle(new ReportUnreturnedGoodsCommand(
                putbackWorkId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.reportId(),
                request.pickTaskId(),
                request.quantity(),
                request.reason(),
                clock.instant())));
    }
}

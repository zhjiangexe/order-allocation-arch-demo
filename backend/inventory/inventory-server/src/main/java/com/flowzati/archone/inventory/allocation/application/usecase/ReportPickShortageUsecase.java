package com.flowzati.archone.inventory.allocation.application.usecase;

import com.flowzati.archone.inventory.allocation.application.invocation.ReportPickShortageCommand;
import com.flowzati.archone.inventory.allocation.application.service.PickShortageService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 揀貨時貨少了：那一格先停用等複查，缺的數量改從別格拿，別格也沒有就等補貨。重送時不會再做一次。 */
@Service
public class ReportPickShortageUsecase {

    private final PickShortageService pickShortageService;

    public ReportPickShortageUsecase(PickShortageService pickShortageService) {
        this.pickShortageService = pickShortageService;
    }

    @Transactional
    public void execute(ReportPickShortageCommand command) {
        pickShortageService.report(command);
    }
}

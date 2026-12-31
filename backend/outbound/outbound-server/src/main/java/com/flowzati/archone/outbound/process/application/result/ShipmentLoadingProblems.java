package com.flowzati.archone.outbound.process.application.result;

import java.util.List;
import java.util.UUID;

/** 班車上一張有問題的出貨單。 */
public record ShipmentLoadingProblems(UUID shipmentId, String externalOrderNo, List<LoadingProblem> problems) {

    public ShipmentLoadingProblems {
        problems = List.copyOf(problems);
    }
}

package com.flowzati.archone.inbound.entrypoint.rest.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/** 列出這一車有到的全部商品，取代先前的驗收結果。 */
public record ReinspectArrivalRequest(
        @NotEmpty @Valid List<CompleteInspectionRequest.Line> lines,
        /** 良品還沒到齊時必填，意思與驗收時相同。 */
        Boolean moreExpected,
        @NotBlank @Size(max = 512) String reason) {}

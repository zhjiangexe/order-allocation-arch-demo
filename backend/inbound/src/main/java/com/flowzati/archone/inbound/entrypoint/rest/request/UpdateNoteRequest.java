package com.flowzati.archone.inbound.entrypoint.rest.request;

import jakarta.validation.constraints.Size;

public record UpdateNoteRequest(@Size(max = 1000) String note) {}

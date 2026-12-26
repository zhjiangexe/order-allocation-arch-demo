package com.flowzati.archone.inbound.entrypoint.rest.request;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ConfirmArrivalRequest(@NotNull UUID arrivalId) {}

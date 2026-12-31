package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record StageCartonRequest(@NotNull UUID scannedDockDoorId) {}

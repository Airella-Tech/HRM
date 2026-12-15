
package com.airella.hrm.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record PendingActionRequest(
        @NotNull(message = "Pending action ID is required")
        UUID pendingActionId
) {}

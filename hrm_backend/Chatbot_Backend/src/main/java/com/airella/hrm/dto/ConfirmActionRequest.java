package com.airella.hrm.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ConfirmActionRequest(
        UUID conversationId,
        @NotNull UUID confirmationId,
        @NotNull Boolean confirmed
) {
}
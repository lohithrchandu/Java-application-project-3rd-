package com.gather.backend.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record PaymentSimulationRequest(
        @NotBlank String providerOrderId,
        @NotBlank @Pattern(regexp = "SUCCESS|FAILURE|CANCELLED")
        String outcome) {
}

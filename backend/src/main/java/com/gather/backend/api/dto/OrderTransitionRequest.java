package com.gather.backend.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record OrderTransitionRequest(
        @NotBlank @Pattern(regexp = "PICKED_UP|DELIVERED")
        String status) {
}

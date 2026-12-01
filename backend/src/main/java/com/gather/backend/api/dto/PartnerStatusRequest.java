package com.gather.backend.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record PartnerStatusRequest(
        @NotBlank @Pattern(regexp = "AVAILABLE|BUSY|OFFLINE")
        String status) {
}

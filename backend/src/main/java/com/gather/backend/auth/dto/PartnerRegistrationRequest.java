package com.gather.backend.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import models.PartnerCategory;

public record PartnerRegistrationRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 100) String password,
        @NotBlank @Size(max = 160) String name,
        @NotNull Double x,
        @NotNull Double y,
        @NotNull PartnerCategory category) {
}

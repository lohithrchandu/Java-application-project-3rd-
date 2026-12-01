package com.gather.backend.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record MenuItemRequest(
        @NotBlank @Size(max = 160) String name,
        @NotNull @DecimalMin("0.0") Double price,
        @NotNull Boolean available) {
}

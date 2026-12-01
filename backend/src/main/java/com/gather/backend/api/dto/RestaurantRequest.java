package com.gather.backend.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RestaurantRequest(
        @NotBlank @Size(max = 160) String name,
        @NotNull Double x,
        @NotNull Double y,
        @NotNull Boolean open) {
}

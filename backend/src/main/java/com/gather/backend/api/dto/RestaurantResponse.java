package com.gather.backend.api.dto;

public record RestaurantResponse(
        String id,
        String name,
        double x,
        double y,
        boolean open) {
}

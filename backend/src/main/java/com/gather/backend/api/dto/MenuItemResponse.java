package com.gather.backend.api.dto;

public record MenuItemResponse(
        String id,
        String name,
        double price,
        boolean available) {
}

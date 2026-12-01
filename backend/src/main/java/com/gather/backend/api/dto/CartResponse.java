package com.gather.backend.api.dto;

import java.util.List;

public record CartResponse(List<Item> items, double subtotal) {
    public record Item(
            String menuItemId,
            String restaurantId,
            String name,
            double unitPrice,
            int quantity) {
    }
}

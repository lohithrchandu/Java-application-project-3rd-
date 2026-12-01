package com.gather.backend.api.dto;

import java.time.LocalDateTime;

public record OrderResponse(
        String id,
        String number,
        String status,
        double total,
        double fee,
        LocalDateTime placedAt,
        String assignedPartnerId,
        String restaurantId,
        String restaurantName,
        String customerEmail) {
}

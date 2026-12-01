package com.gather.backend.api.dto;

import java.time.LocalDateTime;
import java.util.List;

public record AdminPaymentResponse(
        String providerOrderId,
        String orderNumber,
        String status,
        long amount,
        String currency,
        String failureDescription,
        LocalDateTime createdAt,
        List<String> orderIds) {
}

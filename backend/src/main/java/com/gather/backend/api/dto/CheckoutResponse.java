package com.gather.backend.api.dto;

public record CheckoutResponse(
        String paymentMode,
        long amount,
        String currency,
        String orderNumber,
        String providerOrderId) {
}
